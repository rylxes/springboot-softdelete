package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeletableEntity;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;

@Entity
public class Binder extends SoftDeletableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "shelf_id", insertable = false, updatable = false)
    private Shelf shelf;

    public Long getId() {
        return id;
    }
}
