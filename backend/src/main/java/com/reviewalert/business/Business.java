package com.reviewalert.business;

import java.time.Instant;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "businesses")
public class Business {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "business_name", nullable = false)
    private String businessName;

    /** The column is called maps_url but holds the Google place id (decision 21). */
    @Column(name = "maps_url", nullable = false)
    private String placeId;

    /** Null until the owner connects Telegram (decision 37). */
    @Column(name = "telegram_chat_id")
    private String telegramChatId;

    private String email;

    private String status;

    /** The owner who added the business. Null for the prototype businesses until their owner is assigned (decision 32). */
    @Column(name = "owner_id")
    private Integer ownerId;

    /** Stored as timestamp without time zone; the value is UTC (hibernate.jdbc.time_zone=UTC). */
    @Column(name = "created_at", insertable = false, updatable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant createdAt;

    protected Business() {
    }

    public Business(String businessName, String placeId, String telegramChatId) {
        this.businessName = businessName;
        this.placeId = placeId;
        this.telegramChatId = telegramChatId;
        this.status = "active";
    }

    /** A business an owner added through the API: active, with no Telegram chat yet. */
    public static Business forOwner(int ownerId, String businessName, String placeId) {
        Business business = new Business(businessName, placeId, null);
        business.ownerId = ownerId;
        return business;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getId() {
        return id;
    }

    public String getBusinessName() {
        return businessName;
    }

    public String getPlaceId() {
        return placeId;
    }

    public String getTelegramChatId() {
        return telegramChatId;
    }

    public String getEmail() {
        return email;
    }

    public Integer getOwnerId() {
        return ownerId;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
