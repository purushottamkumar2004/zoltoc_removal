package com.insightzz.alertService.config.site;

import jakarta.persistence.*;
import lombok.*;


/** One sending number (DATABASE.md 2.5). Not read by the sender yet. Schema: Flyway V2. */
@Entity
@Table(name = "whatsapp_account")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WhatsAppAccountEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "phone_number_id", length = 50, nullable = false)
    private String phoneNumberId;

    @Column(name = "waba_id", length = 50)
    private String wabaId;

    @Column(name = "display_phone", length = 30)
    private String displayPhone;

    /** Name of the property that holds the token, never the token itself. */
    @Column(name = "token_key", length = 100, nullable = false)
    private String tokenKey;

    @Builder.Default
    @Column(name = "is_default", nullable = false)
    private boolean defaultAccount = false;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;
}
