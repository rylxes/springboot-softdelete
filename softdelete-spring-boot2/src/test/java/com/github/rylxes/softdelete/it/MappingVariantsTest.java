package com.github.rylxes.softdelete.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** Relation mappings beyond @ManyToOne + mappedBy. */
class MappingVariantsTest extends AbstractIT {

    @Autowired PlaylistRepository playlists;
    @Autowired SongRepository songs;
    @Autowired PersonRepository people;
    @Autowired PassportRepository passports;

    @Test
    void unidirectionalOneToManyWithJoinColumn_cascadesAndRestores() {
        Long id = inTx(() -> {
            Playlist p = new Playlist("p");
            p.getSongs().add(new Song("a"));
            p.getSongs().add(new Song("b"));
            p.getSongs().forEach(em::persist);
            em.persist(p);
            return p.getId();
        });

        playlists.softDeleteById(id);
        assertThat(songs.count()).isZero();
        assertThat(songs.countTrashed()).isEqualTo(2);

        playlists.restoreById(id);
        assertThat(songs.count()).isEqualTo(2);
    }

    @Test
    void owningOneToOne_cascades() {
        Person person = people.save(new Person("p"));
        Passport passport = new Passport("A123");
        passport.setPerson(person);
        passports.save(passport);

        people.softDelete(person);
        assertThat(passports.count()).isZero();
        people.restoreById(person.getId());
        assertThat(passports.count()).isEqualTo(1);
    }
}
