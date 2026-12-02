package com.suwon.festival.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.util.UriComponentsBuilder;

import com.suwon.festival.entity.Member;
import com.suwon.festival.repository.MemberRepository;
import com.suwon.festival.security.AppLoginTicketService;
import com.suwon.festival.service.AuthService;

// iOS 앱 구글 · 카카오 로그인: 로그인 창(별도 쿠키) → 1회용 토큰을 앱 주소로 → 앱 웹뷰가 토큰 + verifier 로 세션 받기
@SpringBootTest
@ActiveProfiles("test")
class AppOAuthLoginTest {

  private static final String VERIFIER = "app-secret-verifier-0123456789-abcdefghijklmnop";
  private static final String CHALLENGE = AppLoginTicketService.challengeOf(VERIFIER);

  @Autowired
  private WebApplicationContext context;

  @MockitoBean
  private AuthService authService;

  @MockitoBean
  private MemberRepository memberRepository;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    Member member = mock(Member.class);
    when(member.getId()).thenReturn(1L);
    when(authService.googleLogin(anyString(), isNull())).thenReturn(member);
    when(authService.kakaoLogin(anyString(), isNull())).thenReturn(member);
    when(memberRepository.existsById(anyLong())).thenReturn(true);
  }

  /** 앱 로그인 창 흐름: 시작 → 콜백. 콜백 응답을 돌려줌 */
  private MockHttpServletResponse appWindowLogin(String provider, MockHttpSession authWindow, String code, boolean wrongState)
      throws Exception {
    MockHttpServletResponse start = mockMvc.perform(get("/api/auth/" + provider + "/login")
        .param("app", "ios").param("challenge", CHALLENGE).session(authWindow)).andReturn().getResponse();
    String state = UriComponentsBuilder.fromUriString(start.getHeader("Location")).build()
        .getQueryParams().getFirst("state");
    var req = get("/api/auth/" + provider + "/callback").session(authWindow)
        .param("state", wrongState ? "attacker" : state);
    if (code != null) req = req.param("code", code);
    return mockMvc.perform(req).andReturn().getResponse();
  }

  private String tokenFrom(MockHttpServletResponse res) {
    String location = res.getHeader("Location");
    assertThat(location).startsWith("suwonbible://auth?token=");
    return location.substring("suwonbible://auth?token=".length());
  }

  private MockHttpServletResponse exchange(MockHttpSession webView, String token, String verifier) throws Exception {
    return mockMvc.perform(get("/api/auth/app-login").session(webView).header("X-Suwon-App", "ios")
        .param("token", token).param("verifier", verifier)).andReturn().getResponse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"google", "kakao"})
  void appLogin_handsTokenToApp_thenWebViewGetsSession(String provider) throws Exception {
    MockHttpSession authWindow = new MockHttpSession();
    String token = tokenFrom(appWindowLogin(provider, authWindow, "auth-code", false));
    assertThat(authWindow.getAttribute("memberId")).isNull(); // 로그인 창 쪽엔 세션을 만들지 않음

    MockHttpSession webView = new MockHttpSession();
    MockHttpServletResponse res = exchange(webView, token, VERIFIER);
    assertThat(res.getHeader("Location")).isEqualTo("/");
    assertThat(webView.getAttribute("memberId")).isEqualTo(1L);
  }

  @ParameterizedTest
  @ValueSource(strings = {"google", "kakao"})
  void token_canBeUsedOnlyOnce(String provider) throws Exception {
    String token = tokenFrom(appWindowLogin(provider, new MockHttpSession(), "auth-code", false));
    exchange(new MockHttpSession(), token, VERIFIER);

    MockHttpSession again = new MockHttpSession();
    assertThat(exchange(again, token, VERIFIER).getHeader("Location")).isEqualTo("/login.html?error=state");
    assertThat(again.getAttribute("memberId")).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {"google", "kakao"})
  void wrongVerifier_isRejected_andBurnsToken(String provider) throws Exception {
    String token = tokenFrom(appWindowLogin(provider, new MockHttpSession(), "auth-code", false));
    MockHttpSession attacker = new MockHttpSession();
    assertThat(exchange(attacker, token, "stolen-token-without-verifier").getHeader("Location"))
        .isEqualTo("/login.html?error=state");
    assertThat(attacker.getAttribute("memberId")).isNull();
    // 틀린 시도로 토큰은 없어짐 → 진짜 verifier 로도 못 씀
    assertThat(exchange(new MockHttpSession(), token, VERIFIER).getHeader("Location"))
        .isEqualTo("/login.html?error=state");
  }

  @ParameterizedTest
  @ValueSource(strings = {"google", "kakao"})
  void appWindow_errorsGoBackToApp(String provider) throws Exception {
    assertThat(appWindowLogin(provider, new MockHttpSession(), "auth-code", true).getHeader("Location"))
        .isEqualTo("suwonbible://auth?error=state");
    assertThat(appWindowLogin(provider, new MockHttpSession(), null, false).getHeader("Location"))
        .isEqualTo("suwonbible://auth?error=cancelled");
  }

  @ParameterizedTest
  @ValueSource(strings = {"google", "kakao"})
  void webLogin_withoutApp_isUnchanged(String provider) throws Exception {
    // 같은 세션에서 앱 흐름을 시작했다가 일반 웹 로그인을 다시 시작하면 앱 표시는 지워짐
    MockHttpSession session = new MockHttpSession();
    mockMvc.perform(get("/api/auth/" + provider + "/login").param("app", "ios").param("challenge", CHALLENGE).session(session));
    MockHttpServletResponse start = mockMvc.perform(get("/api/auth/" + provider + "/login").session(session))
        .andReturn().getResponse();
    String state = UriComponentsBuilder.fromUriString(start.getHeader("Location")).build()
        .getQueryParams().getFirst("state");
    MockHttpServletResponse res = mockMvc.perform(get("/api/auth/" + provider + "/callback").session(session)
        .param("code", "auth-code").param("state", state)).andReturn().getResponse();
    assertThat(res.getHeader("Location")).isEqualTo("/");
    assertThat(session.getAttribute("memberId")).isEqualTo(1L);
  }

  @ParameterizedTest
  @ValueSource(strings = {"google", "kakao"})
  void withoutAppHeader_isRejected_andTokenStaysForApp(String provider) throws Exception {
    // 다른 사이트 링크로 연 경우(로그인 CSRF) — 헤더가 없어 거절, 토큰은 그대로라 앱은 이어서 쓸 수 있음
    String token = tokenFrom(appWindowLogin(provider, new MockHttpSession(), "auth-code", false));
    MockHttpSession victim = new MockHttpSession();
    MockHttpServletResponse res = mockMvc.perform(get("/api/auth/app-login").session(victim)
        .param("token", token).param("verifier", VERIFIER)).andReturn().getResponse();
    assertThat(res.getHeader("Location")).isEqualTo("/login.html?error=state");
    assertThat(victim.getAttribute("memberId")).isNull();
    assertThat(exchange(new MockHttpSession(), token, VERIFIER).getHeader("Location")).isEqualTo("/");
  }

  @ParameterizedTest
  @ValueSource(strings = {"google", "kakao"})
  void linkIntent_isNeverAppLogin(String provider) throws Exception {
    MockHttpSession session = new MockHttpSession();
    mockMvc.perform(get("/api/auth/" + provider + "/login").param("app", "ios").param("link", "1")
        .param("challenge", CHALLENGE).session(session));
    assertThat(session.getAttribute("oauthAppChallenge:" + provider)).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {"google", "kakao"})
  void badChallenge_fallsBackToWebLogin(String provider) throws Exception {
    MockHttpSession session = new MockHttpSession();
    mockMvc.perform(get("/api/auth/" + provider + "/login").param("app", "ios").param("challenge", "short").session(session));
    assertThat(session.getAttribute("oauthAppChallenge:" + provider)).isNull();
  }
}
