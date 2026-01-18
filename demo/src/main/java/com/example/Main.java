package com.example;

import java.sql.Statement;
import java.sql.Types;
import java.io.FileInputStream;
import java.nio.file.Paths;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Random;

import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;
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
            //copyInsertTest(conn);
            largeBatchInsertExample(conn, 1000000);
            conn.close();
            
        } catch (Exception e){
            System.err.println(e);
        }
       
    }

    private static void copyInsertTest(Connection conn) {
        try{
            PGConnection pgConn = conn.unwrap(PGConnection.class);
            CopyManager copyManager = pgConn.getCopyAPI();

            long start = System.nanoTime(); 

            try (FileInputStream in = new FileInputStream("/var/lib/postgresql/copy/employees.csv")){
                long rows = copyManager.copyIn("COPY employees FROM STDIN WITH (FORMAT csv, HEADER true)", in);
            }
            long end = System.nanoTime();
            double ms = (end - start) / 1_000_000.0;

            System.out.println("COPY FROM STDIN time: " + ms + " ms");
        } catch (Exception e){
            System.err.println(e);
        }
        

    }

    private static void getRefCursorFromFunctionExample(Connection conn) {
        try{
            
            Statement stmt = conn.createStatement();
            stmt.execute("CREATE OR REPLACE FUNCTION refcursorfunc() RETURNS refcursor AS '" +
                " DECLARE " +
                "    mycurs refcursor; " +
                " BEGIN " +
                "    OPEN mycurs FOR SELECT * FROM employees where id <= 10; " +
                "    RETURN mycurs; " +
                " END;' language plpgsql");
            stmt.close();

            
            // Курсоры работают внутри транзакции
            conn.setAutoCommit(false);

            // Вызываем функцию
            CallableStatement func = conn.prepareCall("{? = call refcursorfunc() }");
            func.registerOutParameter(1, Types.OTHER);
            func.execute();
            ResultSet results = (ResultSet) func.getObject(1);
            int rowsCounter = 0;
            while (results.next()) {
                System.out.println(results.getString("surname"));
                rowsCounter++;
            }
            results.close();
            func.close();

            System.out.println("Обработано "+ rowsCounter + " строк");
        }catch (SQLException e){
            System.err.println("Ошибка: " + e.getMessage());
        }
    }


    private static void cursorUsageExample(Connection conn) {
        try{
            conn.setAutoCommit(false);
            Statement st = conn.createStatement();

            // тут включается в работу курсор
            st.setFetchSize(5000);

            long timeStart = System.currentTimeMillis();

            ResultSet rs = st.executeQuery("SELECT surname, email FROM employees");
            int employee_count = 0;
            while (rs.next()){
                employee_count++;
            }
            rs.close();
            long timeFinish = System.currentTimeMillis();
            double duration  = timeFinish - timeStart;
            System.out.printf("Было обработано %d строк за %.2f ms %n", employee_count, duration);


            // Выключаем курсор
            st.setFetchSize(0);
            
            // Закрываем statement 
            st.close();

        }catch (SQLException e){
            System.err.println("Ошибка: " + e.getMessage());
        }
    }

    private static void functionExample(Connection conn) {
        try{
            CallableStatement upperFunc = conn.prepareCall("{? = call upper( ? ) }");
            upperFunc.registerOutParameter(1, Types.VARCHAR); // что функция возвращает
            upperFunc.setString(2, "lowercase to uppercase"); // передаем параметр
            upperFunc.execute(); // выполняем 
            String upperCased = upperFunc.getString(1); // берем результат функции
            upperFunc.close(); // освобождаем ресурсы

            System.out.println(upperCased);
        }catch (SQLException e){
            System.err.println("Ошибка: " + e.getMessage());
        }
        

    }

    private static void setofFunc(Connection conn){

        try {
            Statement stmt = conn.createStatement();
            stmt.execute("CREATE OR REPLACE FUNCTION setoffunc() RETURNS SETOF int AS " +
                "' SELECT 1 UNION SELECT 2;' LANGUAGE sql");
            ResultSet rs = stmt.executeQuery("SELECT * FROM setoffunc()");
            while (rs.next()) {
                System.out.println(rs.getInt("setoffunc"));
            }
            rs.close();
            stmt.close();
        } catch (SQLException e) {
            System.err.println("Ошибка: " + e.getMessage());
        }
        
    }
   


    private static void atomacityTest(Connection conn) {
        String sql = "SELECT * FROM employees;";
        String newSql = " UPDATE employees SET salary = 88888 WHERE id = 11;";

        try (Statement stmt = conn.createStatement()){
            conn.setAutoCommit(false);
            stmt.executeQuery(sql);
            stmt.executeUpdate(newSql);
            System.out.println("Выполнено без коммита");
            ResultSet rs = stmt.executeQuery("SELECT * FROM employees");
            while (rs.next()){
                System.out.println(rs.getString("surname") + " : " + rs.getInt("salary"));
            }
            conn.commit();

            
        }catch(Exception e){
            System.err.println("Ошибка: " + e.getMessage());
        }
        


    }

    private static void consistencyTest(Connection conn) {

        try (Statement stmt = conn.createStatement()){
            conn.setAutoCommit(false);
            stmt.executeQuery("UPDATE employees SET salary = -100 WHERE id=11");
            System.out.println("Выполнено!");
            ResultSet rs = stmt.executeQuery("SELECT * FROM employees");
            while (rs.next()){
                System.out.println(rs.getString("surname") + " : " + rs.getInt("salary"));
            }
            conn.commit();

            
        }catch(Exception e){
            System.err.println("Ошибка: " + e.getMessage());
        }
        


    }


    private static void nonRepeatableReadTest(Connection conn) {

        try (Statement stmt = conn.createStatement()){
            conn.setAutoCommit(false);
            stmt.executeQuery("UPDATE employees SET salary = 100 WHERE id=11");
            System.out.println("Выполнено!");
            ResultSet rs = stmt.executeQuery("SELECT * FROM employees");
            while (rs.next()){
                System.out.println(rs.getString("surname") + " : " + rs.getInt("salary"));
            }
            conn.commit();

            
        }catch(Exception e){
            System.err.println("Ошибка: " + e.getMessage());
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



    private static void largeBatchInsertExample(Connection conn, int batchSize){
        String sql = "INSERT INTO employees (surname, email, salary) VALUES (?, ?, ?)";
        
      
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