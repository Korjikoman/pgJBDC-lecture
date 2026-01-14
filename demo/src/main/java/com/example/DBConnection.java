package com.example;

import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;

public class DBConnection {
    public final String connectURL = "jdbc:postgresql://localhost:5432/testdb"; 
    private Connection conn = null; 
    private Properties properties;  

    private String BASE_PATH = Paths.get("demo/src/main/certs").toAbsolutePath().toString();

    public DBConnection(){
        properties = new Properties();

        properties.setProperty("user", "postgres");
        properties.setProperty("password", "");
        
        properties.setProperty("escapeSyntaxCallMode", "callIfNoReturn");



        properties.setProperty("ssl", "true");
        properties.setProperty("sslmode", "require");

        properties.setProperty("sslcert", BASE_PATH+"/postgresql.crt");
        properties.setProperty("sslkey", BASE_PATH+"/postgresql.pk8");
        properties.setProperty("sslrootcert", BASE_PATH+"/root.crt");
        properties.setProperty("sslpassword", "123456");
        //properties.setProperty("reWriteBatchedInserts", "true");

                
    }

    public Connection getConnection(){
        try{
            conn = DriverManager.getConnection(connectURL, properties); 
        }catch (SQLException e){
            System.err.println(e.getMessage());
        }

        return conn;
    }
}
