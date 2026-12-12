package com.github.rylxes.softdelete.it;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;

import java.util.ArrayList;
import java.util.List;

/** Hard (plain) parent with JPA cascade ALL + orphan removal to soft children. */
@Entity
public class Basket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToMany(mappedBy = "basket", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Egg> eggs = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public List<Egg> getEggs() {
        return eggs;
    }
}
