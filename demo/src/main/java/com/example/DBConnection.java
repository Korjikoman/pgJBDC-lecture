package com.example;

import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;

import org.postgresql.core.SqlCommand;
import org.postgresql.util.PSQLException;

public class DBConnection {
    public final String connectURL = "jdbc:postgresql://localhost:5432/testdb?socketFactory=org.newsclub.net.unix.AFUNIXSocketFactory$FactoryArg&socketFactoryArg=/run/postgresql/.s.PGSQL.5432"; 
    private Connection conn = null; 
    private Properties properties;  

    private String BASE_PATH = Paths.get("demo/src/main/certs").toAbsolutePath().toString();

    public DBConnection(){
        properties = new Properties();

        properties.setProperty("user", "postgres");
        properties.setProperty("password", "");
        properties.setProperty("ssl", "false");
        
        properties.setProperty("escapeSyntaxCallMode", "callIfNoReturn"); // показывает, как драйвер преобразует синтаксис 
        // escape-вызовов JDBC в базовый SQL для вызова процедур или функций
        properties.setProperty("reWriteBatchedInserts", "true"); //увеличивает производительность
        properties.setProperty("prepareThreshold", "3"); // Определяет количество выполнений 
                                    //client-side prepared statements перед тем как переключиться на server-side.
        properties.setProperty("binaryTransfer", "true"); // передать все двоичные типы с сервера PostgreSQL в драйвер JDBC в их двоичной форме.
        properties.setProperty("loggerLevel", "TRACE");
        

        // properties.setProperty("ssl", "true");
        // properties.setProperty("sslmode", "require");
        // properties.setProperty("sslcert", BASE_PATH+"/postgresql.crt");
        // properties.setProperty("sslkey", BASE_PATH+"/postgresql.pk8");
        // properties.setProperty("sslrootcert", BASE_PATH+"/root.crt");
        // properties.setProperty("sslpassword", "123456");

                
    }

    public Connection getConnection(){
        try{
            conn = DriverManager.getConnection(connectURL, properties);
            System.out.println("Соединение установлено успешно.");
             
        }catch (SQLException e){
            String message = e.getMessage(); 
            String sqlState = e.getSQLState(); // код описания неверного состояния или ошибки при выполнении SQL-запроса 
            int errorCode = e.getErrorCode();
            System.err.printf("Ошибка подключения: %s,\nSQLState: %s\nErrorCode: %d\n", message, sqlState, errorCode);
            
            if (e instanceof PSQLException){
                PSQLException psqlException = (PSQLException) e;
                if (psqlException.getServerErrorMessage() != null){
                    System.err.println("Серверная ошибка: " + psqlException.getServerErrorMessage().getDetail());
                }
            }
            throw new RuntimeException("Не удалось подключиться к Базе: " + e);
        }

        return conn;
    }
}
