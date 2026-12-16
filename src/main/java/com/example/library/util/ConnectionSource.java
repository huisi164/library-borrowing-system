package com.example.library.util;

import java.sql.Connection;
import java.sql.SQLException;

@FunctionalInterface
public interface ConnectionSource {
    Connection get() throws SQLException;
}
