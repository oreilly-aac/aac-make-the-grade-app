package mtg.admin.adminsignin.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An administrator row in the Test Database; the table is created and seeded by Test Administration. */
@Entity
@Table(name = "administrators")
public class Administrator {

    @Id
    private String userid;

    @Column(nullable = false)
    private String salt;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    protected Administrator() {
    }

    public Administrator(String userid, String salt, String passwordHash) {
        this.userid = userid;
        this.salt = salt;
        this.passwordHash = passwordHash;
    }

    public String getUserid() {
        return userid;
    }

    public String getSalt() {
        return salt;
    }

    public String getPasswordHash() {
        return passwordHash;
    }
}
