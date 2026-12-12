package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.*;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@SoftDeleteRetention("never")
public class Track extends SoftDeletableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @ManyToOne
    private Album album;

    public Track() {
    }

    public Track(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Album getAlbum() {
        return album;
    }

    public void setAlbum(Album album) {
        this.album = album;
    }
}
