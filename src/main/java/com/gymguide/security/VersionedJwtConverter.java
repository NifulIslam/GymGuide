package com.gymguide.security;

import com.gymguide.user.UserRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Turns a signature-verified JWT into an {@link AuthUser}, rejecting tokens whose
 * version no longer matches the account (password reset, "log out everywhere", deletion).
 */
@Component
public class VersionedJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository users;

    public VersionedJwtConverter(UserRepository users) {
        this.users = users;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UUID id;
        try {
            id = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException e) {
            throw new InvalidBearerTokenException("Invalid subject");
        }
        Number ver = jwt.getClaim(TokenService.VERSION_CLAIM);
        var user = users.findById(id).orElseThrow(() -> new InvalidBearerTokenException("Unknown account"));
        if (ver == null || ver.intValue() != user.getTokenVersion()) {
            throw new InvalidBearerTokenException("Session expired");
        }
        return new UsernamePasswordAuthenticationToken(
                new AuthUser(user.getId(), user.getUsername()), jwt, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
