package com.sentinel.core.security;

import com.sentinel.core.model.entity.MonitoredApp;
import com.sentinel.core.repository.MonitoredAppRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ApiKeyAuthFilter extends OncePerRequestFilter {
    public static final String API_KEY_HEADER="X-API-KEY";
    public static final String AUTHENTICATED_APP_ATTR = "AUTHENTICATED_APP";
    private final MonitoredAppRepository monitoredAppRepository;
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request){
        return !request.getRequestURI().startsWith("/api/v1/ingest");

    }
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException{
        String rawApiKey=request.getHeader(API_KEY_HEADER);
        if(rawApiKey==null || rawApiKey.isBlank()){
             sendUnauthorized(response,"Missing X-API-KEY header");
             return;
        }
        String hashedKey=sha256Hex(rawApiKey.trim());
        Optional<MonitoredApp> appOpt=monitoredAppRepository.findByApiKeyHashAndActiveTrue(hashedKey);
        if(appOpt.isEmpty()){
            sendUnauthorized(response,"Invalid or inactive X-API-KEY");
            return;
        }
        request.setAttribute(AUTHENTICATED_APP_ATTR,appOpt.get());
        filterChain.doFilter(request,response);
    }

    private String sha256Hex(String input){
        try {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            byte[] hashBytes=digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        }catch (NoSuchAlgorithmException e){
            throw new IllegalStateException("SHA-256 algorithm not available");
        }
    }

    private void sendUnauthorized(HttpServletResponse response,String message) throws IOException{
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\": \"" + message + "\"}");
    }

}
