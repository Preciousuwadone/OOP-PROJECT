/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package biometricsign.insystem;

/**
 *
 * @author Precious Uwadone
 */

public class User {
    
    private String firstname;
    private String surname;
    private String dateOfBirth;
    private String phone;
    private String email;
    private String gender;
    private String passportPath;
    private String fingerprintData;
    private String role;
    private String unit;
    private String username;
    private String passwordHash;

    public User(String firstname, String surname, String dateOfBirth, String phone, String email,
                String gender, String passportPath, String fingerprintData, String role,
                String unit, String username, String passwordHash) {
        this.firstname = firstname;
        this.surname = surname;
        this.dateOfBirth = dateOfBirth;
        this.phone = phone;
        this.email = email;
        this.gender = gender;
        this.passportPath = passportPath;
        this.fingerprintData = fingerprintData;
        this.role = role;
        this.unit = unit;
        this.username = username;
        this.passwordHash = passwordHash;
    }

    // Getters and Setters
    public String getFirstname() { return firstname; }
    public void setFirstname(String firstname) { this.firstname = firstname; }

    public String getSurname() { return surname; }
    public void setSurname(String surname) { this.surname = surname; }

    public String getDateOfBirth() { return dateOfBirth; }
    public void setDateOfBirth(String dateOfBirth) { this.dateOfBirth = dateOfBirth; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }

    public String getPassportPath() { return passportPath; }
    public void setPassportPath(String passportPath) { this.passportPath = passportPath; }

    public String getFingerprintData() { return fingerprintData; }
    public void setFingerprintData(String fingerprintData) { this.fingerprintData = fingerprintData; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    @Override
    public String toString() {
        return "User{" +
                "username='" + username + '\'' +
                ", email='" + email + '\'' +
                ", unit='" + unit + '\'' +
                '}';
    }
}