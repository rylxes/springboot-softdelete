package com.github.rylxes.softdelete.it;

import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinTable;
import javax.persistence.ManyToMany;
import javax.persistence.OneToMany;

import java.util.HashSet;
import java.util.Set;

/** Plain entity with join-table collections of a soft-deletable entity. */
@Entity
public class Article {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToMany
    @JoinTable(name = "article_labels")
    private Set<Label> labels = new HashSet<>();

    @OneToMany
    @JoinTable(name = "article_pinned")
    private Set<Label> pinned = new HashSet<>();

    public Long getId() {
        return id;
    }

    public Set<Label> getLabels() {
        return labels;
    }

    public Set<Label> getPinned() {
        return pinned;
    }
}
