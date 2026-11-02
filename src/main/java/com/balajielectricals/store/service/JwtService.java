package com.balajielectricals.store.service;

import com.balajielectricals.store.config.AppProperties;
import com.balajielectricals.store.domain.AdminUser;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class JwtService {

    public record IssuedToken(String value, long expiresInSeconds, List<String> roles) {
    }

    private final JwtEncoder encoder;
    private final AppProperties.Jwt props;
    private final Clock clock;

    public JwtService(JwtEncoder encoder, AppProperties appProperties, Clock clock) {
        this.encoder = encoder;
        this.props = appProperties.jwt();
        this.clock = clock;
    }

    public IssuedToken issue(AdminUser user) {
        Instant now = clock.instant();
        Duration lifetime = Duration.ofMinutes(props.expirationMinutes());
        List<String> roles = List.of(user.getRole());

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(user.getUsername())
                .issuedAt(now)
                .expiresAt(now.plus(lifetime))
                .claim("roles", roles)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, lifetime.toSeconds(), roles);
    }
}
