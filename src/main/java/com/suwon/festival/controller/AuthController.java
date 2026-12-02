package com.suwon.festival.controller;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.suwon.festival.entity.Member;
import com.suwon.festival.repository.LoginMethodRepository;
import com.suwon.festival.repository.MemberRepository;
import com.suwon.festival.security.AppLoginTicketService;
import com.suwon.festival.security.OAuthStateManager;
import com.suwon.festival.service.AuthService;
import com.suwon.festival.service.MemberService;
import com.suwon.festival.service.RememberLoginService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

  private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AuthController.class);

  private final AuthService authService;
  private final LoginMethodRepository loginMethodRepository;
  private final MemberRepository memberRepository;
  private final OAuthStateManager stateManager;
  private final MemberService memberService;
  private final RememberLoginService rememberLoginService;
  private final AppLoginTicketService appLoginTicketService;

  // ===== 소셜 로그인 설정값 (프로필별 properties에서 주입) =====
  @Value("${kakao.rest-api-key}")
  private String kakaoClientId;
  @Value("${kakao.redirect-uri}")
  private String kakaoRedirectUri;

  @Value("${google.client-id}")
  private String googleClientId;
  @Value("${google.redirect-uri}")
  private String googleRedirectUri;

  @Value("${naver.client-id}")
  private String naverClientId;
  @Value("${naver.redirect-uri}")
  private String naverRedirectUri;

  // ===== 로그인 시작: 프론트는 /api/auth/{제공자}/login 만 호출 =====
  //   → 서버가 현재 환경(dev/prod)에 맞는 인증 주소를 만들어 이동시킴
  //   → HTML에 localhost·client_id를 하드코딩하지 않아도 됨
  @GetMapping("/kakao/login")
  public ResponseEntity<Void> kakaoLogin(@RequestParam(required = false) String link,
      @RequestParam(required = false) String app, @RequestParam(required = false) String challenge,
      HttpSession session) {
    rememberIntent(session, "kakao", link);
    rememberAppChallenge(session, "kakao", app, link, challenge); // 카카오도 앱 웹뷰 밖(사파리)으로 새는 일이 있어 구글과 같은 흐름
    String url = UriComponentsBuilder.fromUriString("https://kauth.kakao.com/oauth/authorize")
        .queryParam("client_id", kakaoClientId)
        .queryParam("redirect_uri", kakaoRedirectUri)
        .queryParam("response_type", "code")
        .queryParam("state", stateManager.issue(session, "kakao"))
        .encode().build().toUriString();
    return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
  }

  @GetMapping("/google/login")
  public ResponseEntity<Void> googleLogin(@RequestParam(required = false) String link,
      @RequestParam(required = false) String app, @RequestParam(required = false) String challenge,
      HttpSession session) {
    rememberIntent(session, "google", link);
    rememberAppChallenge(session, "google", app, link, challenge);
    String url = UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
        .queryParam("client_id", googleClientId)
        .queryParam("redirect_uri", googleRedirectUri)
        .queryParam("response_type", "code")
        .queryParam("scope", "openid") // 식별값만 필요. 이메일 · 이름은 요청하지 않음
        .queryParam("state", stateManager.issue(session, "google"))
        .encode().build().toUriString();
    return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
  }

  @GetMapping("/naver/login")
  public ResponseEntity<Void> naverLogin(@RequestParam(required = false) String link, HttpSession session) {
    rememberIntent(session, "naver", link);
    String url = UriComponentsBuilder.fromUriString("https://nid.naver.com/oauth2.0/authorize")
        .queryParam("response_type", "code")
        .queryParam("client_id", naverClientId)
        .queryParam("redirect_uri", naverRedirectUri)
        .queryParam("state", stateManager.issue(session, "naver"))
        .encode().build().toUriString();
    return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
  }

  // ===== 콜백: state 검증 → 통과해야만 로그인/계정 연결 진행 =====
  //   code 가 없으면(사용자가 동의 화면에서 취소 등) 로그인 페이지로 돌려보냄
  @GetMapping("/kakao/callback")
  public ResponseEntity<Void> kakaoCallback(@RequestParam(required = false) String code,
      @RequestParam(required = false) String state, HttpSession session,
      HttpServletRequest request, HttpServletResponse response) {
    String appChallenge = (String) session.getAttribute(APP_CHALLENGE + "kakao");
    if (appChallenge != null) return appCallback("kakao", code, state, appChallenge, session);
    ResponseEntity<Void> rejected = rejectIfInvalid("kakao", code, state, session);
    if (rejected != null) return rejected;
    Long currentMemberId = linkTarget("kakao", session); // 마이페이지 "연동하기"면 지금 회원에 붙임, 아니면 신규/일반 로그인
    Member member = authService.kakaoLogin(code, currentMemberId);
    request.changeSessionId(); // 로그인 성공 시 세션 ID 교체 (세션 고정 공격 방지, 저장된 값은 유지)
    session.setAttribute("memberId", member.getId());
    remember(member.getId(), request, response);
    return redirect("/");
  }

  // 구글 콜백
  @GetMapping("/google/callback")
  public ResponseEntity<Void> googleCallback(@RequestParam(required = false) String code,
      @RequestParam(required = false) String state, HttpSession session,
      HttpServletRequest request, HttpServletResponse response) {
    String appChallenge = (String) session.getAttribute(APP_CHALLENGE + "google");
    if (appChallenge != null) return appCallback("google", code, state, appChallenge, session);
    ResponseEntity<Void> rejected = rejectIfInvalid("google", code, state, session);
    if (rejected != null) return rejected;
    Long currentMemberId = linkTarget("google", session);
    Member member = authService.googleLogin(code, currentMemberId);
    request.changeSessionId(); // 로그인 성공 시 세션 ID 교체 (세션 고정 공격 방지, 저장된 값은 유지)
    session.setAttribute("memberId", member.getId());
    remember(member.getId(), request, response);
    return redirect("/");
  }

  // 네이버 콜백
  @GetMapping("/naver/callback")
  public ResponseEntity<Void> naverCallback(@RequestParam(required = false) String code,
      @RequestParam(required = false) String state, HttpSession session,
      HttpServletRequest request, HttpServletResponse response) {
    ResponseEntity<Void> rejected = rejectIfInvalid("naver", code, state, session);
    if (rejected != null) return rejected;
    Long currentMemberId = linkTarget("naver", session);
    Member member = authService.naverLogin(code, state, currentMemberId);
    request.changeSessionId(); // 로그인 성공 시 세션 ID 교체 (세션 고정 공격 방지, 저장된 값은 유지)
    session.setAttribute("memberId", member.getId());
    remember(member.getId(), request, response);
    return redirect("/");
  }

  /**
   * state 가 틀리면 ?error=state, code 가 없으면(동의 취소) ?error=cancelled 로 보냄. 통과하면 null.
   * 이미 로그인된 상태(마이페이지에서 계정 연결 중)면 login.html 대신 mypage.html 로 돌려보냄.
   */
  private ResponseEntity<Void> rejectIfInvalid(String provider, String code, String state, HttpSession session) {
    boolean stateOk = stateManager.verify(session, provider, state); // 성공·실패 상관없이 1회용으로 소모
    String backPage = session.getAttribute("memberId") != null ? "/mypage.html" : "/login.html";
    if (!stateOk) return redirect(backPage + "?error=state");
    if (code == null || code.isBlank()) return redirect(backPage + "?error=cancelled");
    return null;
  }

  // ===== iOS 앱 로그인 (구글 · 카카오) =====
  //   구글은 웹뷰 안 로그인을 막고(disallowed_useragent), 카카오는 카카오톡 · 사파리로 새는 일이 있어
  //   앱은 iOS 로그인 창으로 간다. 그 창은 앱 웹뷰와 쿠키가 따로라 → 성공하면 1회용 토큰을 앱 주소로 넘기고,
  //   앱 웹뷰가 /app-login 에서 토큰 + verifier 를 내면 웹뷰 쪽에 세션 · 로그인 유지 쿠키를 만든다
  private static final String APP_CHALLENGE = "oauthAppChallenge:"; // + 제공자
  static final String APP_CALLBACK = "suwonbible://auth";

  // iOS 앱의 로그인 창에서 시작했으면 표시 (콜백에서 세션 대신 1회용 토큰을 앱으로 넘김)
  // 연동(?link=1)은 웹뷰 로그인 상태가 필요해 앱 로그인 창으로는 하지 않음 (연동 의도를 버리고 새 회원이 생기지 않게)
  private void rememberAppChallenge(HttpSession session, String provider, String app, String link, String challenge) {
    if ("ios".equals(app) && !"1".equals(link) && AppLoginTicketService.isValidChallenge(challenge)) {
      session.setAttribute(APP_CHALLENGE + provider, challenge);
    } else {
      session.removeAttribute(APP_CHALLENGE + provider);
    }
  }

  private ResponseEntity<Void> appCallback(String provider, String code, String state, String challenge,
      HttpSession session) {
    session.removeAttribute(APP_CHALLENGE + provider);
    session.removeAttribute(LINK_INTENT + provider); // 앱 로그인 창은 연동 없이 로그인만
    boolean stateOk = stateManager.verify(session, provider, state);
    if (!stateOk) return redirect(APP_CALLBACK + "?error=state");
    if (code == null || code.isBlank()) return redirect(APP_CALLBACK + "?error=cancelled");
    String token;
    try {
      Member member = "kakao".equals(provider)
          ? authService.kakaoLogin(code, null)
          : authService.googleLogin(code, null);
      token = appLoginTicketService.issue(member.getId(), challenge);
    } catch (RuntimeException e) {
      log.warn("앱 {} 로그인 실패: {}", provider, e.toString());
      return redirect(APP_CALLBACK + "?error=failed");
    }
    if (token == null) return redirect(APP_CALLBACK + "?error=failed");
    return redirect(APP_CALLBACK + "?token=" + token);
  }

  // 앱 웹뷰가 여는 주소: 토큰이 맞으면 이 웹뷰에 로그인 (세션 + 로그인 유지 쿠키)
  //   앱 웹뷰만 붙이는 헤더가 있어야 함: 다른 사이트 링크로는 헤더를 못 붙여서,
  //   공격자가 자기 토큰 링크를 남에게 열게 해 자기 계정으로 로그인시키는 것(로그인 CSRF)을 막는다
  static final String APP_HEADER = "X-Suwon-App";

  @GetMapping("/app-login")
  public ResponseEntity<Void> appLogin(@RequestParam(required = false) String token,
      @RequestParam(required = false) String verifier,
      HttpServletRequest request, HttpServletResponse response) {
    if (!"ios".equals(request.getHeader(APP_HEADER))) return redirect("/login.html?error=state");
    Long memberId = appLoginTicketService.consume(token, verifier);
    if (memberId == null || !memberRepository.existsById(memberId)) return redirect("/login.html?error=state");
    HttpSession session = request.getSession(true);
    request.changeSessionId(); // 세션 고정 공격 방지
    session.setAttribute("memberId", memberId);
    remember(memberId, request, response);
    return redirect("/");
  }

  // ===== 로그인 vs 계정 연동 구분 =====
  //   로그인 유지 쿠키로 세션이 되살아난 기기(공용 PC 등)에서 다른 사람이 "로그인"을 누르면
  //   그 사람 소셜 계정이 앞사람 계정에 붙지 않도록, 연동은 마이페이지가 ?link=1 로 시작했을 때만 한다
  private static final String LINK_INTENT = "oauthLink:";

  private void rememberIntent(HttpSession session, String provider, String link) {
    boolean linking = "1".equals(link) && session.getAttribute("memberId") != null;
    session.setAttribute(LINK_INTENT + provider, linking);
  }

  private Long linkTarget(String provider, HttpSession session) {
    Object linking = session.getAttribute(LINK_INTENT + provider);
    session.removeAttribute(LINK_INTENT + provider);
    return Boolean.TRUE.equals(linking) ? (Long) session.getAttribute("memberId") : null;
  }

  // 30일 로그인 유지 쿠키. 실패해도(DB 잠깐 오류) 이번 로그인은 세션으로 그대로 진행
  private void remember(Long memberId, HttpServletRequest request, HttpServletResponse response) {
    try {
      rememberLoginService.issue(memberId, request, response);
    } catch (RuntimeException e) {
      log.warn("로그인 유지 쿠키 발급 실패: {}", e.toString());
    }
  }

  private ResponseEntity<Void> redirect(String path) {
    return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(path)).build();
  }

  @GetMapping(value = "/me", produces = "application/json")
  public Map<String, Object> me(HttpSession session, HttpServletRequest request, HttpServletResponse response) {
    Long memberId = (Long) session.getAttribute("memberId");
    // 다른 브라우저에서 탈퇴한 회원의 세션이 남아 있으면 로그아웃 상태로 정리
    if (memberId != null && !memberRepository.existsById(memberId)) {
      rememberLoginService.revoke(request, response);
      session.invalidate();
      memberId = null;
    }
    Map<String, Object> result = new HashMap<>();
    result.put("loggedIn", memberId != null);
    result.put("memberId", memberId);

    // ===== 마이페이지에서 "이미 연동된 소셜"을 구분해서 보여주기 위한 목록 =====
    if (memberId != null) {
      List<String> linkedProviders = loginMethodRepository.findByMemberId(memberId).stream()
          .map(loginMethod -> loginMethod.getProvider())
          .toList();
      result.put("linkedProviders", linkedProviders);
      try {
        result.put("nickname", memberService.ensureNickname(memberId)); // 없으면(가입 직후 · 옛 회원) 이때 랜덤으로 붙임
      } catch (DataIntegrityViolationException sameMoment) {
        // 다른 새 회원이 같은 순간 같은 랜덤 이름을 먼저 저장(UNIQUE) → 이번 응답엔 빼고, 다음 /me 때 다시 붙임
      }
    }

    return result;
  }

  @PostMapping("/logout")
  public String logout(HttpSession session, HttpServletRequest request, HttpServletResponse response) {
    rememberLoginService.revoke(request, response); // 이 기기의 로그인 유지도 끝냄 (다른 기기는 그대로)
    session.invalidate();
    return "로그아웃 완료";
  }

}
