package com.suwon.festival.security;

import java.io.IOException;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.suwon.festival.service.RememberLoginService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * 로그인 유지 쿠키로 세션 되살리기 (RememberLoginService 참고).
 * 세션에 로그인(memberId)이 없고 유지 쿠키가 있을 때만 DB 를 한 번 봄 → 되살린 뒤로는 세션으로 처리.
 * 그림 · CSS · JS 같은 정적 파일 요청은 건너뜀 (한 화면이 수십 개를 동시에 불러 세션이 여러 개 생기지 않게).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10) // 보안 헤더 필터 다음, 컨트롤러 전
public class RememberLoginFilter extends OncePerRequestFilter {

  private static final Logger log = LoggerFactory.getLogger(RememberLoginFilter.class);
  private static final Pattern STATIC_FILE =
      Pattern.compile(".*\\.(js|css|png|jpe?g|gif|svg|webp|avif|ico|woff2?|ttf|map|txt|xml|webmanifest)$");

  private final RememberLoginService rememberLoginService;

  public RememberLoginFilter(RememberLoginService rememberLoginService) {
    this.rememberLoginService = rememberLoginService;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return STATIC_FILE.matcher(request.getRequestURI().toLowerCase()).matches();
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    HttpSession existing = request.getSession(false);
    boolean loggedIn = existing != null && existing.getAttribute("memberId") != null;
    if (!loggedIn && rememberLoginService.hasCookie(request)) {
      try {
        Long memberId = rememberLoginService.restore(request, response);
        if (memberId != null) {
          HttpSession session = request.getSession(true);
          if (existing != null) request.changeSessionId(); // 비로그인 세션 → 로그인: ID 교체 (세션 고정 방지, OAuth state 는 유지)
          session.setAttribute("memberId", memberId);
        }
      } catch (RuntimeException e) {
        // DB 가 잠깐 안 되면 비로그인으로 그냥 진행 (화면은 뜨고, 다음 요청에서 다시 시도)
        log.warn("로그인 유지 쿠키 확인 실패: {}", e.toString());
      }
    }
    chain.doFilter(request, response);
  }
}
