package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteDisabledException;
import com.github.rylxes.softdelete.event.EntityForceDeletedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** softdelete.tables.switched_off_gadget.enabled=false (application.properties). */
class TableSwitchTest extends AbstractIT {

    @Autowired GadgetRepository gadgets;

    @Test
    void switchedOff_deleteIsPermanent() {
        Gadget g = gadgets.save(new Gadget("g"));
        gadgets.delete(g);

        assertThat(rows("switched_off_gadget")).isZero();
        assertThat(recorder.events).hasAtLeastOneElementOfType(EntityForceDeletedEvent.class);
    }

    @Test
    void switchedOff_entityManagerRemoveIsPermanent() {
        Gadget g = gadgets.save(new Gadget("g"));
        inTx(() -> em.remove(em.find(Gadget.class, g.getId())));
        assertThat(rows("switched_off_gadget")).isZero();
    }

    @Test
    void switchedOff_explicitSoftDeleteIsRefused() {
        Gadget g = gadgets.save(new Gadget("g"));
        assertThatThrownBy(() -> gadgets.softDelete(g)).isInstanceOf(SoftDeleteDisabledException.class);
        assertThat(gadgets.findById(g.getId())).isPresent();
    }

    @Test
    void switchedOff_previouslyTrashedRowsStayHidden_andCanBeRestored() {
        jdbc.update("INSERT INTO switched_off_gadget (name, deleted_at) VALUES (?, ?)", "old", Timestamp.from(T0));
        assertThat(gadgets.findAll()).isEmpty();
        assertThat(gadgets.countTrashed()).isEqualTo(1);

        gadgets.restoreAllTrashed();
        assertThat(gadgets.findAll()).extracting(Gadget::getName).containsExactly("old");
    }
}
