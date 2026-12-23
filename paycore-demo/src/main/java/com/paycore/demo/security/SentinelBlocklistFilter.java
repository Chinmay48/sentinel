package com.paycore.demo.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@RequiredArgsConstructor
@Component
public class SentinelBlocklistFilter extends OncePerRequestFilter {

    private final StringRedisTemplate redisTemplate;
    private Long appId;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request)  {
       String uri=request.getRequestURI();
       return uri.startsWith("/sentinel/enforce") || uri.startsWith("/actuator");
    }

    protected  void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException{
        String clientIp=extractClientIp(request);
        String blockKey="sentinel:blocklist:"+appId+":"+clientIp;
        if(Boolean.TRUE.equals(redisTemplate.hasKey(blockKey))){
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Blocked by Sentinel security policy\",\"ip\":\"" + clientIp + "\"}");
            return;
        }
        filterChain.doFilter(request,response);
    }
    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
