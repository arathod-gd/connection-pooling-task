package com.example.connectionpooling.datasource;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.logging.Logger;

public class SingleConnectionDataSource implements DataSource, AutoCloseable {
    private final Connection physicalConnection;
    private final Connection sharedConnection;

    public SingleConnectionDataSource(String jdbcUrl, String username, String password) {
        try {
            this.physicalConnection = DriverManager.getConnection(jdbcUrl, username, password);
            this.sharedConnection = createSharedConnectionProxy(physicalConnection);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to create the single database connection", e);
        }
    }

    @Override
    public Connection getConnection() {
        return sharedConnection;
    }

    @Override
    public Connection getConnection(String username, String password) {
        return sharedConnection;
    }

    @Override
    public PrintWriter getLogWriter() {
        throw new UnsupportedOperationException("Not implemented");
    }

    @Override
    public void setLogWriter(PrintWriter out) {
        throw new UnsupportedOperationException("Not implemented");
    }

    @Override
    public void setLoginTimeout(int seconds) {
        throw new UnsupportedOperationException("Not implemented");
    }

    @Override
    public int getLoginTimeout() {
        throw new UnsupportedOperationException("Not implemented");
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw new SQLFeatureNotSupportedException("Not implemented");
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        if (iface.isInstance(this)) {
            return iface.cast(this);
        }
        throw new SQLException("Unsupported unwrap type: " + iface.getName());
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) {
        return iface.isInstance(this);
    }

    @Override
    public void close() {
        try {
            physicalConnection.close();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to close the single database connection", e);
        }
    }

    private Connection createSharedConnectionProxy(Connection delegate) {
        InvocationHandler handler = new SingleConnectionInvocationHandler(delegate);
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class[]{Connection.class},
                handler
        );
    }

    private static final class SingleConnectionInvocationHandler implements InvocationHandler {
        private final Connection delegate;

        private SingleConnectionInvocationHandler(Connection delegate) {
            this.delegate = delegate;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String methodName = method.getName();

            if ("close".equals(methodName)) {
                return null;
            }
            if ("isClosed".equals(methodName)) {
                return delegate.isClosed();
            }
            if ("unwrap".equals(methodName) && args != null && args.length == 1) {
                Class<?> unwrapType = (Class<?>) args[0];
                if (unwrapType.isInstance(proxy)) {
                    return proxy;
                }
                if (unwrapType.isInstance(delegate)) {
                    return delegate;
                }
            }
            if ("isWrapperFor".equals(methodName) && args != null && args.length == 1) {
                Class<?> unwrapType = (Class<?>) args[0];
                return unwrapType.isInstance(proxy) || unwrapType.isInstance(delegate);
            }

            return method.invoke(delegate, args);
        }
    }
}
