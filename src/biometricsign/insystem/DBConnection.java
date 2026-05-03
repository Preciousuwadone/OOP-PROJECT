/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package biometricsign.insystem;

import java.sql.Connection;
import java.sql.DriverManager;

/**
 *
 * @author Precious Uwadone
 */
public class DBConnection {
    public static Connection getConnection() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            return DriverManager.getConnection("jdbc:mysql://localhost:3306/signin_system", "root", "12345");
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}