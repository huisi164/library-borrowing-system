package com.example.library.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class DemoDatabaseGuardTest {
    private static Connection fakeConnection(String catalog, String selectedDatabase,
                                             AtomicInteger executeUpdateCalls, AtomicBoolean executeQueryCalled) {
        return (Connection) Proxy.newProxyInstance(DemoDatabaseGuardTest.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getCatalog":
                            return catalog;
                        case "createStatement":
                            return fakeStatement(selectedDatabase, executeUpdateCalls, executeQueryCalled);
                        case "toString":
                            return "FakeConnection";
                        default:
                            if (method.getReturnType() == boolean.class) {
                                return false;
                            }
                            return null;
                    }
                });
    }

    private static Statement fakeStatement(String selectedDatabase, AtomicInteger executeUpdateCalls,
                                           AtomicBoolean executeQueryCalled) {
        return (Statement) Proxy.newProxyInstance(DemoDatabaseGuardTest.class.getClassLoader(),
                new Class<?>[]{Statement.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "executeQuery":
                            executeQueryCalled.set(true);
                            assertEquals("SELECT DATABASE()", args[0]);
                            return fakeResultSet(selectedDatabase);
                        case "executeUpdate":
                            executeUpdateCalls.incrementAndGet();
                            return 99;
                        case "close":
                            return null;
                        default:
                            if (method.getReturnType() == boolean.class) {
                                return false;
                            }
                            return null;
                    }
                });
    }

    private static ResultSet fakeResultSet(String selectedDatabase) {
        AtomicBoolean first = new AtomicBoolean(true);
        return (ResultSet) Proxy.newProxyInstance(DemoDatabaseGuardTest.class.getClassLoader(),
                new Class<?>[]{ResultSet.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "next":
                            return first.getAndSet(false);
                        case "getString":
                            return selectedDatabase;
                        case "close":
                            return null;
                        default:
                            if (method.getReturnType() == boolean.class) {
                                return false;
                            }
                            return null;
                    }
                });
    }

    @Test
    void rejectsSimilarDatabaseNameBeforeAnyWrite() throws SQLException {
        AtomicInteger writes = new AtomicInteger();
        AtomicBoolean queryCalled = new AtomicBoolean();
        Connection conn = fakeConnection("library_demo_db_review", "library_demo_db_review", writes, queryCalled);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> DemoDatabaseGuard.requireExpected(conn));

        assertTrue(error.getMessage().contains("library_demo_db_review"));
        assertEquals(0, writes.get(), "被拒绝时不得执行任何写入");
        assertTrue(!queryCalled.get(), "getCatalog 不匹配后立即停止");
    }

    @Test
    void rejectsNullCatalogAndStopsBeforeQuery() throws SQLException {
        AtomicInteger writes = new AtomicInteger();
        AtomicBoolean queryCalled = new AtomicBoolean();
        Connection conn = fakeConnection(null, DemoDatabaseGuard.EXPECTED_DATABASE, writes, queryCalled);

        assertThrows(IllegalStateException.class, () -> DemoDatabaseGuard.requireExpected(conn));
        assertEquals(0, writes.get());
        assertTrue(!queryCalled.get());
    }

    @Test
    void rejectsWhenSelectDatabaseReturnsDifferentOrNullName() throws SQLException {
        AtomicInteger writes = new AtomicInteger();
        AtomicBoolean queryCalled = new AtomicBoolean();
        Connection different = fakeConnection(DemoDatabaseGuard.EXPECTED_DATABASE,
                "library_demo_db_review", writes, queryCalled);
        assertThrows(IllegalStateException.class, () -> DemoDatabaseGuard.requireExpected(different));
        assertEquals(0, writes.get());
        assertTrue(queryCalled.get());

        Connection empty = fakeConnection(DemoDatabaseGuard.EXPECTED_DATABASE, null, writes,
                new AtomicBoolean());
        assertThrows(IllegalStateException.class, () -> DemoDatabaseGuard.requireExpected(empty));
        assertEquals(0, writes.get());
    }

    @Test
    void acceptsExactDatabaseNameWithoutWriting() throws SQLException {
        AtomicInteger writes = new AtomicInteger();
        Connection ok = fakeConnection(DemoDatabaseGuard.EXPECTED_DATABASE,
                DemoDatabaseGuard.EXPECTED_DATABASE, writes, new AtomicBoolean());

        assertEquals("library_demo_db", DemoDatabaseGuard.requireExpected(ok));
        assertEquals(0, writes.get());
    }

    @Test
    void stopsWhenMetadataQueryFails() {
        Connection failing = (Connection) Proxy.newProxyInstance(DemoDatabaseGuardTest.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getCatalog":
                            return DemoDatabaseGuard.EXPECTED_DATABASE;
                        case "createStatement":
                            throw new SQLException("metadata query failed", "HY000", 0);
                        default:
                            if (method.getReturnType() == boolean.class) {
                                return false;
                            }
                            return null;
                    }
                });
        assertThrows(SQLException.class, () -> DemoDatabaseGuard.requireExpected(failing));
    }
}
