package com.ffms.resqeats.user.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.ffms.resqeats.common.entity.BaseEntity;
import com.ffms.resqeats.user.enums.UserRole;
import com.ffms.resqeats.user.enums.UserStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * User entity per SRS Section 7.2.
 * Supports phone/OTP and email/password authentication.
 *
 * <p>A user is either a customer or a restaurant owner
 * ({@link com.ffms.resqeats.user.enums.UserRole}). Owners reach their own data
 * through {@code Restaurant.ownerId}; there is no tenant filtering.</p>
 */
@Entity
@Table(name = "users", uniqueConstraints = {
        @UniqueConstraint(columnNames = "phone"),
        @UniqueConstraint(columnNames = "email")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User extends BaseEntity {

    @Column(name = "phone", length = 20, unique = true)
    @JsonProperty("phone")
    private String phone;

    @Email
    @Column(name = "email", length = 255, unique = true)
    @JsonProperty("email")
    private String email;

    @JsonIgnore
    @Size(max = 255)
    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", length = 20, nullable = false)
    @JsonProperty("role")
    @Builder.Default
    private UserRole role = UserRole.CUSTOMER_USER;

    @Column(name = "name", length = 100)
    @JsonProperty("name")
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    @JsonProperty("status")
    @Builder.Default
    private UserStatus status = UserStatus.ACTIVE;

    /**
     * Optional home city (FK → mkt_city). Not required to use the app — it only
     * seeds the default location on the customer's browse filter. Owners carry
     * their location on the restaurant instead.
     */
    @Column(name = "city_id")
    private Long cityId;

    @Column(name = "district_id")
    private Long districtId;

    /**
        * Associated merchant for MERCHANT_USER role users.
        * Per SRS: MERCHANT_USER users can only access their own merchant's outlets.
     */
    @Column(name = "merchant_id")
    @JsonProperty("merchant_id")
    private Long merchantId;

    /**
     * Associated outlet for OUTLET_USER role users.
     * Per SRS: OUTLET_USER can only access their assigned outlet.
     */
    @Column(name = "outlet_id")
    @JsonProperty("outlet_id")
    private Long outletId;

    // OAuth2 fields
//    @Column(name = "oauth2_provider", length = 30)
//    @JsonProperty("oauth2_provider")
//    private String oauth2Provider;
//
//    @Column(name = "oauth2_provider_id", length = 255)
//    @JsonProperty("oauth2_provider_id")
//    private String oauth2ProviderId;


    // Notification preferences
//    @Column(name = "push_notifications_enabled")
//    @JsonProperty("push_notifications_enabled")
//    @Builder.Default
//    private Boolean pushNotificationsEnabled = true;
//
//    @Column(name = "fcm_token", length = 500)
//    @JsonProperty("fcm_token")
//    private String fcmToken;
//
//    @Column(name = "apns_token", length = 500)
//    @JsonProperty("apns_token")
//    private String apnsToken;

    /**
     * Get full name for display purposes.
     */


    /**
     * Check if user is a restaurant owner.
     */
    public boolean isMerchant() {
        return role == UserRole.MERCHANT_USER;
    }

    /**
     * Check if user is a customer.
     */
    public boolean isCustomer() {
        return role == UserRole.CUSTOMER_USER;
    }
}
