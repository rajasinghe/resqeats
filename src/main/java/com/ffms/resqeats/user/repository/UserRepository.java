package com.ffms.resqeats.user.repository;

import com.ffms.resqeats.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * User repository.
 *
 * <p>Lookups are unscoped: a user only ever reaches their own record (via the
 * authenticated principal's id) or their own restaurant's rows (scoped by
 * {@code Restaurant.ownerId} in the owner services). There is no tenant
 * dimension to filter on.</p>
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);

    Optional<User> findByEmail(String email);

    Optional<User> findByPhoneOrEmail(String phone, String email);

    boolean existsByPhone(String phone);

    boolean existsByEmail(String email);
}
