package cl.vesper.auth;

import jakarta.persistence.*;

@Entity
@Table(name = "addresses")
class Address {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserAccount user;

    @Column(nullable = false, length = 180)
    private String street;

    @Column(length = 20)
    private String number;

    @Column(length = 30)
    private String apartment;

    @Column(nullable = false, length = 100)
    private String commune;

    @Column(nullable = false, length = 100)
    private String region;

    @Column(name = "postal_code", length = 20)
    private String postalCode;

    protected Address() {
    }

    Address(UserAccount user) {
        this.user = user;
    }

    void replace(AuthDtos.AddressInput input) {
        this.street = input.street().strip();
        this.number = UserService.optional(input.number());
        this.apartment = UserService.optional(input.apartment());
        this.commune = input.commune().strip();
        this.region = input.region().strip();
        this.postalCode = UserService.optional(input.postalCode());
    }

    long userId() {
        return user.getId();
    }

    AuthDtos.AddressView view() {
        return new AuthDtos.AddressView(id, street, number, apartment, commune, region, postalCode);
    }
}
