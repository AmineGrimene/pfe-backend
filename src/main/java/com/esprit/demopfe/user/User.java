package com.esprit.demopfe.user;

import com.esprit.demopfe.catalog.Project;
import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "users")
public class User
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id ;
    private String firstName;
    private String lastName;
    private String email ;
    private String password;
    @Column(name = "photo_filename")
    private String photoFilename;
    @Enumerated(EnumType.ORDINAL)
    private Role role;
    private boolean active;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id")
    private User manager;

    @ManyToMany
    @JoinTable(name = "user_project_assignments", schema = "public",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "project_id"))
    private Set<Project> projects = new HashSet<>();

    public boolean hasPhoto() {
        return photoFilename != null;
    }

    String photoFilename() {
        return photoFilename;
    }

    void setPhotoFilename(String photoFilename) {
        this.photoFilename = photoFilename;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public User getManager() {
        return manager;
    }

    void setManager(User manager) {
        this.manager = manager;
    }

    Set<Project> getProjects() {
        return projects;
    }

    public boolean hasAssignedProject(long projectId) {
        return projects.stream().anyMatch(project -> project.getId() == projectId);
    }
}
