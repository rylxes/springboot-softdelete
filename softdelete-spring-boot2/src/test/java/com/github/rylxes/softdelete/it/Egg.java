package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeletableEntity;
import com.github.rylxes.softdelete.SoftDeleteUnique;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.ManyToOne;

@Entity
public class Egg extends SoftDeletableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @SoftDeleteUnique
    @Column(unique = true, length = 60)
    private String code;

    @ManyToOne
    private Basket basket;

    public Egg() {
    }

    public Egg(String code, Basket basket) {
        this.code = code;
        this.basket = basket;
    }

    public Long getId() {
        return id;
    }
}
