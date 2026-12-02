package com.eventsky.app.modules.user.entity;

import com.eventsky.app.modules.user.constants.SystemRole;
import com.eventsky.app.modules.user.constants.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.UUID;

/**
 * Maps only the columns the code uses; the rest have database defaults. The email is stored in lower case because the column is citext
 * and a lower-case value matches the same way whichever type the query parameter has.
 */
@Entity
@Table(name = "users")
@EntityListeners(AuditingEntityListener.class)
public class UserEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "email", nullable = false, columnDefinition = "citext")
	private String email;

	@Column(name = "password_hash")
	private String passwordHash;

	@Column(name = "full_name", nullable = false)
	private String fullName;

	@Column(name = "phone")
	private String phone;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.NAMED_ENUM)
	@Column(name = "system_role", nullable = false, columnDefinition = "system_role")
	private SystemRole systemRole;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.NAMED_ENUM)
	@Column(name = "status", nullable = false, columnDefinition = "user_status")
	private UserStatus status;

	@Column(name = "email_verified_at")
	private Instant emailVerifiedAt;

	@Column(name = "marketing_opt_in", nullable = false)
	private boolean marketingOptIn;

	@Column(name = "pdpa_consented_at")
	private Instant pdpaConsentedAt;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@LastModifiedDate
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected UserEntity() {
	}

	public static UserEntity register(String email, String passwordHash, String fullName, String phone, boolean marketingOptIn,
			Instant pdpaConsentedAt) {
		UserEntity user = new UserEntity();
		user.email = email;
		user.passwordHash = passwordHash;
		user.fullName = fullName;
		user.phone = phone;
		user.systemRole = SystemRole.USER;
		user.status = UserStatus.PENDING_VERIFICATION;
		user.marketingOptIn = marketingOptIn;
		user.pdpaConsentedAt = pdpaConsentedAt;
		return user;
	}

	public void verifyEmail(Instant verifiedAt) {
		this.status = UserStatus.ACTIVE;
		this.emailVerifiedAt = verifiedAt;
	}

	public UUID getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public String getFullName() {
		return fullName;
	}

	public String getPhone() {
		return phone;
	}

	public SystemRole getSystemRole() {
		return systemRole;
	}

	public UserStatus getStatus() {
		return status;
	}

	public Instant getEmailVerifiedAt() {
		return emailVerifiedAt;
	}

	public boolean isMarketingOptIn() {
		return marketingOptIn;
	}

	public Instant getPdpaConsentedAt() {
		return pdpaConsentedAt;
	}
}
