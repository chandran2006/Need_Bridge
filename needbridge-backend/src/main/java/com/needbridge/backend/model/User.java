package com.needbridge.backend.model;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Document(collection = "users")
public class User implements UserDetails {

    @Id
    private String id;

    @NotBlank
    @Indexed(unique = true)
    private String username;

    @NotBlank
    private String password;

    @NotBlank
    private String email;

    @Builder.Default
    private List<Role> roles = List.of(Role.REQUESTER);

    @Builder.Default
    private ProviderProfile providerProfile = new ProviderProfile();

    @Builder.Default
    private VolunteerProfile volunteerProfile = new VolunteerProfile();

    @Builder.Default
    private boolean verified = false;

    @Builder.Default
    private String verificationStatus = "PENDING";

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (roles == null) {
            return List.of();
        }
        return roles.stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role.name()))
                .collect(Collectors.toList());
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Data
    public static class ProviderProfile {
        private String organizationName;
        private String contactPerson;
        private String phone;
        private String address;
        private String coordinates; // GeoJSON string
        private String verificationStatus = "PENDING";
        private boolean active = false;
        /** The provider can pause new opportunities without deactivating stock. */
        private boolean acceptingAllocations = true;
        /** Default search radius in metres, used by the provider dashboard. */
        private double serviceRadiusMeters = 50000;
    }

    @Data
    public static class VolunteerProfile {
        private String skills;
        private String phone;
        private String availability;
        private String status = "AVAILABLE";
        private String vehicleType;
        private int capacity;
        private String verifiedAt;
    }
}
