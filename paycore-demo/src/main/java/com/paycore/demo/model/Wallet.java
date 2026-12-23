package com.paycore.demo.model;


import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "wallets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Wallet {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_identifier",nullable = false,unique = true,length = 100)
    private String userIdentifier;
    @Column(nullable = false,precision = 15,scale = 2)
    private BigDecimal balance;
    @Column(nullable = false)
    @Builder.Default
    private boolean frozen=false;

    @Column(name = "updated_at",nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void onSave(){
        this.updatedAt=Instant.now();
    }

}
