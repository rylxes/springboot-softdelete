package validation.middleware;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Table;

/** Switched off in application.yml (softdelete.tables.pwbt_source.enabled=false): deletes are permanent. */
@Entity
@Table(name = "pwbt_source")
public class PwbtSource extends AbstractBaseEntity {

    @Column(name = "name")
    private String name;

    public PwbtSource() { }
    public PwbtSource(String name) { this.name = name; }
    public String getName() { return name; }
}
