package com.ffms.resqeats.security;

import java.util.*;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.ffms.resqeats.user.entity.User;
import com.ffms.resqeats.user.enums.UserStatus;
import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * The authenticated principal. Injected into handlers with {@code @CurrentUser}.
 *
 * <p>Carries a single authority, {@code ROLE_CUSTOMER_USER} or
 * {@code ROLE_MERCHANT_USER}, which is what {@code @CustomerOnly} and
 * {@code @OwnerOnly} test.</p>
 */
public class CustomUserDetails implements UserDetails {
    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String email;
    private final String phone;
    private final String role;
    private final UserStatus status;

    @JsonIgnore
    private final String password;

    private final Collection<? extends GrantedAuthority> authorities;

    public CustomUserDetails(Long id, String email, String phone, String password,
                             Collection<? extends GrantedAuthority> authorities,
                             String role, UserStatus status) {
        this.id = id;
        this.email = email;
        this.phone = phone;
        this.password = password;
        this.authorities = authorities;
        this.role = role;
        this.status = status;
    }

    public static CustomUserDetails build(User user) {
        String role = user.getRole() != null
                ? user.getRole().name()
                : com.ffms.resqeats.user.enums.UserRole.CUSTOMER_USER.name();

        return new CustomUserDetails(
                user.getId(),
                user.getEmail(),
                user.getPhone(),
                user.getPasswordHash(),
                List.of(new SimpleGrantedAuthority("ROLE_" + role)),
                role,
                user.getStatus());
    }

    // UserDetails methods
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getRole() {
        return role;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email != null ? email : phone;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return status != UserStatus.SUSPENDED;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return status == UserStatus.ACTIVE;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CustomUserDetails user = (CustomUserDetails) o;
        return Objects.equals(id, user.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
