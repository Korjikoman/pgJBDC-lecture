package com.example;

import java.sql.Statement;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Random;

import org.postgresql.PGConnection;
import org.postgresql.jdbc.PgStatement;

public class Main {

    private static final String TABLE_NAME = "employees";
    private static final int SMALL_FETCH_SIZE = 1000; // Небольшой размер для начального запуска
    private static final int OPTIMAL_FETCH_SIZE = 5000; // Возьмем fetch size много больше
    private static final int DEFAULT_FETCH_SIZE = 0; // Дефолт. Берет все строи сразу
    public static void main(String[] args) {


        var dbConnection = new DBConnection();
        
        var conn = dbConnection.getConnection(); // получаем соединение к бд
        
        try{
            
            testFetchSize(conn, DEFAULT_FETCH_SIZE, "(1000 строк)");
            testFetchSize(conn, SMALL_FETCH_SIZE, "(5000 строк)");
            testFetchSize(conn, OPTIMAL_FETCH_SIZE, "(defualt value)");
        } catch (Exception e){
            System.err.println(e);
        }
    }


    private static void displayMemory(String stage){
        System.gc();
        long totalMemory = Runtime.getRuntime().totalMemory();
        long freeMemory = Runtime.getRuntime().freeMemory();
        long usedMemory = totalMemory - freeMemory;
        double usedMB = usedMemory / (1024.0);
        double totalMB = totalMemory / (1024.0);

        System.out.printf("\nПАМЯТЬ :: %s :: %.2f MB Использовано (Общий размер кучи: %.2f MB)\n", stage, usedMB, totalMB);
    }

    private static void testFetchSize(Connection conn, int fetchSize, String label){
        System.out.println("!!! ЗАПУСК ТЕСТА, fetch size = " + fetchSize + "!!!");

        String sql = "SELECT surname, salary FROM " + TABLE_NAME;

        long rowsRead = 0; // для подсчета количества прочитанных строк
        try(Statement stmt = conn.createStatement()){
            
            stmt.setFetchSize(fetchSize);

            System.out.println("Выполнение запроса с fetch size: " + fetchSize);
            displayMemory("1.До выполнения запроса");
            long startTime = System.currentTimeMillis();
            try(ResultSet rs = stmt.executeQuery(sql)) {
                displayMemory("2. После выпонения запроса (Данные загружены/ Курсор открыт)");
                while (rs.next()) {
                    rowsRead++;
                    
                }

                long endTime = System.currentTimeMillis();
                long duration = endTime - startTime;
                System.out.println("ТЕСТ ЗАВЕРШЕН");
                System.out.println("Строк прочитано: " + rowsRead);
                System.out.println("Время выполнения: " + duration + " ms");
                displayMemory("3. После обработки всех строк");

                if (fetchSize == 0) {
                    System.out.println("Режим: ALL_AT_ONCE. Ожидается большой скачок памяти на стадии 2.\n\n");

                }else{
                    System.out.println("Режим: STRAMING. Ожидается низкое и постоянное (без скачков) использование памяти вдоль стадий 1-3\n\n");
                }

            }



        }catch (SQLException e){
            System.err.println("Ошибка при выполнении теста: " + e.getMessage());
        }
    }


    private static void testingThreshold(Connection conn, int threshold){
        String sql = "SELECT surname, salary FROM employees WHERE salary > ?"; // prepared statement
        try (PreparedStatement prst = conn.prepareStatement(sql)){
                
                PgStatement pgStmt = prst.unwrap(PgStatement.class); // извлекаю PgStatement
                
                pgStmt.setPrepareThreshold(threshold); // устанавливаю threshold

                System.out.println("THRESHOLD = " + threshold);

                for (int i = 1; i <= 7; i++){
                    prst.setInt(1, i*30000);

                    long startTime = System.nanoTime();
                    try (ResultSet rs = prst.executeQuery()){
                        while (rs.next()){
                            rs.getString("surname");
                            rs.getInt("salary");
                        }
                    }
                    long endTime = System.nanoTime();

                    long duration = (endTime - startTime) / 1000;
                    
                    if (threshold == 0){
                        System.out.printf("Выполнение %d : CLIENT-SIDE (%d мкс)%n",i,duration);
                    }
                    else if (threshold > 0){
                        if (i < threshold) {
                            System.out.printf("Выполнение #%d: CLIENT-SIDE (%d мкс)%n", i, duration);
                        } else if (i == threshold) {
                            System.out.printf("Выполнение #%d: ПЕРЕХОД на SERVER-SIDE (%d мкс)%n", i, duration);
                        } else {
                            System.out.printf("Выполнение #%d: SERVER-SIDE (%d мкс)%n", i, duration);
                        }
                    }
                }
                
        } catch (Exception e){
            System.err.println(e);
        }
    } 



    private static void largeBatchInsertExample(Connection conn){
        String sql = "INSERT INTO employees (surname, email, salary) VALUES (?, ?, ?)";
        
        int batchSize = 1000000;
        Random random = new Random();
       

        try (PreparedStatement preparedStatement = conn.prepareStatement(sql)){
            conn.setAutoCommit(false);

            

            long startTime = System.nanoTime();
            int r = 0;
            for (int i = 1; i <= batchSize; i++){
                String employee_name = "Employee_" + i;
                String employee_email = "employee"+i+"@gmail.com";



                
                preparedStatement.setString(1, employee_name);
                preparedStatement.setString(2, employee_email);
                preparedStatement.setDouble(3, 40000 + random.nextDouble() * 8000);
                preparedStatement.addBatch();


                if (i % 100 == 0){
                    preparedStatement.executeBatch();
                }
                r += 1;
            }


            conn.commit();
            conn.setAutoCommit(true);

            long endTime = System.nanoTime();
            double durationMs = (endTime - startTime) / 1_000_000.0;

            System.out.printf("largeBatchInsertExample: Добавлено %d записей за %.2f ms (с batch)%n", r, durationMs);

        } catch (Exception e) {
            System.err.println(e);
        }

    }


    private static void nonBatchInsertExample(Connection connection){
    String sql = "INSERT INTO employees (surname, email, salary) VALUES (?, ?, ?)";
    
    long startTime = System.currentTimeMillis();
    int totalRecords = 1000; 
    
    try (PreparedStatement prstatement = connection.prepareStatement(sql)) {
        connection.setAutoCommit(false);
        
        int affected = 0;
        
      
        for (int i = 1; i <= totalRecords; i++) {
            prstatement.setString(1, "Employee" + i);
            prstatement.setString(2, "email" + i + "@gmail.com");
            prstatement.setDouble(3, 30000 + (i * 100));
            
            // Каждая вставка - отдельный запрос к БД
            int result = prstatement.executeUpdate();
            affected += result;
            
           
        }
        
        connection.commit();
        connection.setAutoCommit(true);
        
        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;
        
        System.out.println("БЕЗ BATCH: Добавлено " + affected + " записей за " + duration + " мс");
        System.out.println("Среднее время на запись: " + (duration / (double)totalRecords) + " мс");

    } catch (SQLException e) {
        System.err.println("Ошибка: " + e.getMessage());
        try {
            connection.rollback();
        } catch (SQLException ex) {
            System.err.println("Ошибка при откате: " + ex.getMessage());
        }
    }
}


    private static void batchInsertExample(Connection connection){
        String sql = "INSERT INTO employees (surname, email, salary) VALUES (?, ?, ?)";
        
        
        try (PreparedStatement prstatement = connection.prepareStatement(sql)) {
            connection.setAutoCommit(false);

            prstatement.setString(1, "Gurov");
            prstatement.setString(2, "gurov@gmail.com");
            prstatement.setDouble(3, 110000);
            prstatement.addBatch();

            prstatement.setString(1, "Smirnov");
            prstatement.setString(2, "smirnoOleg@gmail.com");
            prstatement.setDouble(3, 40000);
            prstatement.addBatch();

            prstatement.setString(1, "Sidorova");
            prstatement.setString(2, "sidr@gmail.com");
            prstatement.setDouble(3, 35000);
            prstatement.addBatch();

            prstatement.setString(1, "Kuznetsov");
            prstatement.setString(2, "kuznetsov@gmail.com");
            prstatement.setDouble(3, 99000);
            prstatement.addBatch();
            

            int[] result = prstatement.executeBatch();
            int affected = 0;

            for (int i: result)
                affected += i;
            System.out.println("Добавлено записей: " + affected);

            connection.commit();
            connection.setAutoCommit(true);

        } catch (SQLException e) {
            System.err.println(e);
            try{
                connection.rollback();
            }catch(SQLException ex){
                System.err.println(ex);
            }

        }
    }
}