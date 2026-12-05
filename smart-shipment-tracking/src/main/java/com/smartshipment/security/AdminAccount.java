package com.smartshipment.security;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "admin_account")
public class AdminAccount {
    @Id
    private Integer id;

    @Column(nullable = false, length = 100)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    protected AdminAccount() {
    }

    AdminAccount(String username, String passwordHash) {
        this.id = 1;
        this.username = username;
        this.passwordHash = passwordHash;
    }

    String username() {
        return username;
    }

    String passwordHash() {
        return passwordHash;
    }
}
