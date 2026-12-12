package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.OnSoftDelete;
import com.github.rylxes.softdelete.RelationAction;
import com.github.rylxes.softdelete.SoftDeletableEntity;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.OneToMany;

import java.util.ArrayList;
import java.util.List;

/** Owner-side collection with a declared action, plus a read-only back-reference on Binder. */
@Entity
public class Shelf extends SoftDeletableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToMany
    @JoinColumn(name = "shelf_id")
    @OnSoftDelete(RelationAction.NONE)
    private List<Binder> binders = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public List<Binder> getBinders() {
        return binders;
    }
}
