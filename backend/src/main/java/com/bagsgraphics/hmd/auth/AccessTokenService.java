package com.bagsgraphics.hmd.auth;

import java.time.Instant;
import java.util.List;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.bagsgraphics.hmd.common.AppProperties;
import com.bagsgraphics.hmd.user.User;

/** Issues short-lived access tokens carrying the user's roles and permissions. */
@Service
public class AccessTokenService {

    private final JwtEncoder encoder;
    private final AppProperties props;

    public AccessTokenService(JwtEncoder encoder, AppProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    public String issue(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.jwt().issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.jwt().accessTtl()))
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("roles", List.copyOf(user.roleNames()))
                .claim("perms", List.copyOf(user.permissions()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long expiresInSeconds() {
        return props.jwt().accessTtl().toSeconds();
    }
}
