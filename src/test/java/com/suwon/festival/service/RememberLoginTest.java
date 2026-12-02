package com.suwon.festival.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.suwon.festival.entity.LoginToken;
import com.suwon.festival.entity.Member;
import com.suwon.festival.repository.LoginTokenRepository;
import com.suwon.festival.repository.MemberRepository;
import com.suwon.festival.security.RememberLoginFilter;

import jakarta.servlet.http.Cookie;

// 로그인 유지: 로그인 때 30일 쿠키 발급 → 세션이 없어도 쿠키로 되살림 → 로그아웃 · 탈퇴 · 만료면 끝
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RememberLoginTest {

  @Autowired private WebApplicationContext context;
  @Autowired private RememberLoginFilter filter;
  @Autowired private RememberLoginService service;
  @Autowired private LoginTokenRepository tokenRepository;
  @Autowired private MemberRepository memberRepository;
  @MockitoBean private AuthService authService; // 카카오 · 구글 · 네이버 호출 안 함
  @MockitoBean private KakaoAuthService kakaoAuthService;

  private MockMvc mockMvc;
  private Member member;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).build();
    member = memberRepository.saveAndFlush(Member.create());
    when(authService.kakaoLogin(anyString(), any())).thenReturn(member);
    when(authService.naverLogin(anyString(), anyString(), any())).thenReturn(member);
  }

  @AfterEach
  void resetClock() {
    service.setClock(Clock.systemUTC());
  }

  private String login(Cookie... cookies) throws Exception {
    MockHttpSession session = new MockHttpSession();
    session.setAttribute("oauthState:kakao", "s1");
    var req = get("/api/auth/kakao/callback").param("code", "c").param("state", "s1").session(session);
    if (cookies.length > 0) req = req.cookie(cookies);
    MockHttpServletResponse res = mockMvc.perform(req).andReturn().getResponse();
    assertThat(res.getHeader("Location")).isEqualTo("/");
    return rememberCookieValue(res);
  }

  private static String rememberCookieValue(MockHttpServletResponse res) {
    return res.getHeaders("Set-Cookie").stream()
        .filter(h -> h.startsWith(RememberLoginService.COOKIE + "="))
        .map(h -> h.substring(RememberLoginService.COOKIE.length() + 1, h.indexOf(';')))
        .reduce((a, b) -> b).orElse(null);
  }

  private static String rememberHeader(MockHttpServletResponse res) {
    return res.getHeaders("Set-Cookie").stream()
        .filter(h -> h.startsWith(RememberLoginService.COOKIE + "=")).reduce((a, b) -> b).orElse(null);
  }

  private static Cookie cookie(String value) {
    return new Cookie(RememberLoginService.COOKIE, value);
  }

  private MvcResult me(MockHttpSession session, Cookie... cookies) throws Exception {
    var req = get("/api/auth/me");
    if (session != null) req = req.session(session);
    if (cookies.length > 0) req = req.cookie(cookies);
    return mockMvc.perform(req).andReturn();
  }

  private static boolean loggedIn(MvcResult result) throws Exception {
    return result.getResponse().getContentAsString().contains("\"loggedIn\":true");
  }

  private List<LoginToken> tokens() {
    return tokenRepository.findAll().stream().filter(t -> t.getMemberId().equals(member.getId())).toList();
  }

  @Test
  void login_issuesHttpOnlyCookie_andStoresOnlyHash() throws Exception {
    MockHttpSession session = new MockHttpSession();
    session.setAttribute("oauthState:kakao", "s1");
    MockHttpServletResponse res = mockMvc.perform(get("/api/auth/kakao/callback")
        .param("code", "c").param("state", "s1").session(session)).andReturn().getResponse();

    String header = rememberHeader(res);
    assertThat(header).contains("Max-Age=2592000", "HttpOnly", "SameSite=Lax", "Path=/");
    String value = rememberCookieValue(res);
    assertThat(value).matches("[A-Za-z0-9_-]{43}");
    assertThat(tokens()).hasSize(1);
    assertThat(tokens().get(0).getTokenHash()).isEqualTo(RememberLoginService.hash(value)).isNotEqualTo(value);
  }

  @Test
  void cookie_restoresLogin_withoutSession() throws Exception {
    String value = login();
    MvcResult result = me(null, cookie(value));
    assertThat(loggedIn(result)).isTrue();
    assertThat(result.getResponse().getContentAsString()).contains("\"memberId\":" + member.getId());
    assertThat(result.getRequest().getSession(false).getAttribute("memberId")).isEqualTo(member.getId());
  }

  @Test
  void restore_onAnonymousSession_changesSessionId_andKeepsAttributes() throws Exception {
    String value = login();
    MockHttpSession anonymous = new MockHttpSession();
    anonymous.setAttribute("oauthState:google", "keep");
    String before = anonymous.getId();
    MvcResult result = me(anonymous, cookie(value));
    assertThat(loggedIn(result)).isTrue();
    assertThat(anonymous.getId()).isNotEqualTo(before);
    assertThat(anonymous.getAttribute("oauthState:google")).isEqualTo("keep");
  }

  @Test
  void loginAgain_onSameDevice_replacesOldToken() throws Exception {
    String first = login();
    String second = login(cookie(first));
    assertThat(second).isNotEqualTo(first);
    assertThat(tokens()).hasSize(1);
    assertThat(loggedIn(me(null, cookie(first)))).isFalse();
    assertThat(loggedIn(me(null, cookie(second)))).isTrue();
  }

  @Test
  void logout_deletesThisDeviceToken_andClearsCookie() throws Exception {
    String phone = login();
    String laptop = login();
    MockHttpServletResponse res = mockMvc.perform(post("/api/auth/logout").cookie(cookie(phone)))
        .andReturn().getResponse();
    assertThat(rememberHeader(res)).contains("Max-Age=0");
    assertThat(loggedIn(me(null, cookie(phone)))).isFalse();
    assertThat(loggedIn(me(null, cookie(laptop)))).isTrue(); // 다른 기기는 그대로
  }

  @Test
  void withdraw_deletesAllTokens() throws Exception {
    String phone = login();
    login();
    MockHttpSession session = new MockHttpSession();
    session.setAttribute("memberId", member.getId());
    MockHttpServletResponse res = mockMvc.perform(delete("/api/members/me").session(session))
        .andReturn().getResponse();
    assertThat(res.getStatus()).isEqualTo(200);
    assertThat(rememberHeader(res)).contains("Max-Age=0");
    assertThat(tokens()).isEmpty();
    assertThat(loggedIn(me(null, cookie(phone)))).isFalse();
  }

  @Test
  void expiredToken_isNotRestored_andDeleted() throws Exception {
    String value = login();
    service.setClock(Clock.fixed(LocalDateTime.now(Clock.systemUTC()).plusDays(31).toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    MvcResult result = me(null, cookie(value));
    assertThat(loggedIn(result)).isFalse();
    assertThat(rememberHeader(result.getResponse())).contains("Max-Age=0");
    assertThat(tokens()).isEmpty();
  }

  @Test
  void use_extendsExpiry_slidingWindow() throws Exception {
    String value = login();
    LocalDateTime firstExpiry = tokens().get(0).getExpiresAt();
    LocalDateTime later = LocalDateTime.now(Clock.systemUTC()).plusDays(20);
    service.setClock(Clock.fixed(later.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    MvcResult result = me(null, cookie(value));
    assertThat(loggedIn(result)).isTrue();
    assertThat(rememberHeader(result.getResponse())).contains(value, "Max-Age=2592000"); // 값은 그대로, 만료만 연장
    assertThat(tokens().get(0).getExpiresAt()).isAfter(firstExpiry);
  }

  @Test
  void use_nearMaxAge_capsExpiry_thenRequiresLogin() throws Exception {
    // 계속 써도 발급 뒤 180일이 상한: 170일째 쓰면 남은 10일만, 181일째는 다시 로그인
    String value = login();
    LocalDateTime created = tokens().get(0).getCreatedAt();
    LocalDateTime day170 = created.plusDays(170);
    // 30일 공백 없이 170일째까지 쓴 것처럼 만료를 밀어 둠
    tokens().get(0).touch(day170.minusDays(2), day170.plusDays(28));
    service.setClock(Clock.fixed(day170.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    MvcResult result = me(null, cookie(value));
    assertThat(loggedIn(result)).isTrue();
    assertThat(rememberHeader(result.getResponse())).contains("Max-Age=864000"); // 10일
    assertThat(tokens().get(0).getExpiresAt()).isEqualTo(created.plusDays(180));

    service.setClock(Clock.fixed(created.plusDays(181).toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    assertThat(loggedIn(me(null, cookie(value)))).isFalse();
  }

  @Test
  void purgeExpired_deletesOnlyExpiredRows() throws Exception {
    login();
    service.purgeExpired();
    assertThat(tokens()).hasSize(1);
    service.setClock(Clock.fixed(LocalDateTime.now(Clock.systemUTC()).plusDays(31).toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    service.purgeExpired();
    assertThat(tokens()).isEmpty();
  }

  @Test
  void use_withinOneDay_doesNotRewriteCookie() throws Exception {
    String value = login();
    MvcResult result = me(null, cookie(value));
    assertThat(loggedIn(result)).isTrue();
    assertThat(rememberHeader(result.getResponse())).isNull();
  }

  @Test
  void forgedOrMalformedCookie_isIgnored() throws Exception {
    login();
    assertThat(loggedIn(me(null, cookie("A".repeat(43))))).isFalse(); // 모양은 맞지만 없는 값
    MvcResult weird = me(null, cookie("not a token"));
    assertThat(weird.getResponse().getStatus()).isEqualTo(200);
    assertThat(loggedIn(weird)).isFalse();
  }

  @Test
  void staticFiles_skipRestore() throws Exception {
    String value = login();
    MvcResult result = mockMvc.perform(get("/css/app.css").cookie(cookie(value))).andReturn();
    assertThat(result.getRequest().getSession(false)).isNull();
  }
}
