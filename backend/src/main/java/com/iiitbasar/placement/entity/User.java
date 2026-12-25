package com.iiitbasar.placement.entity;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import com.iiitbasar.placement.enums.Role;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

@Entity 
@Table (name="users")
public class User {

    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(nullable = false, length = 255)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

   @Generated(event = EventType.INSERT)
    @Column(name = "created_at",
        insertable = false,
        updatable = false)
    private LocalDateTime createdAt;    

    public User() {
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

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
         this.role = role;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    
}
