package com.devconnect.infra;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.DataAccessException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConnectionProviderIT {

    @TempDir
    Path tempDirectory;

    @Test
    void failedForeignKeySetupClosesTheOpenedConnection() throws SQLException {
        Path databaseFile = tempDirectory.resolve("connection-provider-it.db");
        AtomicBoolean closed = new AtomicBoolean(false);
        ConnectionProvider connectionProvider = new ConnectionProvider(
                databaseFile,
                jdbcUrl -> failingForeignKeyConnection(jdbcUrl, closed));

        assertThrows(DataAccessException.class, connectionProvider::connection);

        assertTrue(closed.get());
        assertFalse(connectionProvider.hasOpenConnection());
        connectionProvider.close();
    }

    private static Connection failingForeignKeyConnection(String jdbcUrl, AtomicBoolean closed) throws SQLException {
        Connection realConnection = DriverManager.getConnection(jdbcUrl);
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class},
                (proxy, method, args) -> {
                    if ("createStatement".equals(method.getName())) {
                        throw new SQLException("Foreign key configuration failed.");
                    }
                    if ("close".equals(method.getName())) {
                        closed.set(true);
                    }
                    try {
                        return method.invoke(realConnection, args);
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                });
    }
}
