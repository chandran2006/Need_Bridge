import { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { authAPI, adminAuthAPI } from '../services/api';
import i18n from '../i18n';

const AuthContext = createContext(null);

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within AuthProvider');
  }
  return context;
};

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const initAuth = useCallback(async () => {
    try {
      const token = localStorage.getItem('token');
      if (token) {
        const response = await authAPI.me();
        setUser(response.data);
      }
    } catch (err) {
      localStorage.removeItem('token');
      localStorage.removeItem('user');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    initAuth();
  }, [initAuth]);

  const applySession = (data) => {
    const { token, ...userData } = data;
    localStorage.setItem('token', token);
    localStorage.setItem('user', JSON.stringify(userData));
    setUser(userData);
    return userData;
  };

  const login = async (username, password) => {
    try {
      const response = await authAPI.login({ username, password });
      const userData = applySession(response.data);
      setError(null);
      return { success: true, user: userData };
    } catch (err) {
      const message = err.response?.data?.error || i18n.t('auth.loginFailed');
      setError(message);
      return { success: false, error: message };
    }
  };

  const register = async (data) => {
    try {
      const response = await authAPI.register(data);
      const { token, ...userData } = response.data;
      localStorage.setItem('token', token);
      localStorage.setItem('user', JSON.stringify(userData));
      setUser(userData);
      setError(null);
      return { success: true };
    } catch (err) {
      const message = err.response?.data?.error || i18n.t('auth.registrationFailed');
      setError(message);
      return { success: false, error: message };
    }
  };

  const adminRegister = async (data) => {
    try {
      const response = await authAPI.adminRegister(data);
      const userData = applySession(response.data);
      setError(null);
      return { success: true, user: userData };
    } catch (err) {
      const message = err.response?.data?.error || i18n.t('auth.registrationFailed');
      setError(message);
      return { success: false, error: message };
    }
  };

  /** Administrator sign-in: email + password, then the backend role check. */
  const adminLogin = async (email, password) => {
    try {
      const response = await adminAuthAPI.login({ email, password });
      const userData = applySession(response.data);

      if (userData.role !== 'ADMIN') {
        localStorage.removeItem('token');
        localStorage.removeItem('user');
        setUser(null);
        const message = 'This account is not an administrator';
        setError(message);
        return { success: false, error: message };
      }

      setError(null);
      return { success: true, user: userData };
    } catch (err) {
      const message = err.response?.data?.error || 'Administrator sign-in failed';
      setError(message);
      return { success: false, error: message };
    }
  };

  const logout = async () => {
    // Clear the local session first, so a redirect cannot leave the token behind.
    localStorage.removeItem('token');
    localStorage.removeItem('user');
    setUser(null);
    try {
      await authAPI.logout();
    } catch (err) {
      // Ignore logout errors: the local session is already gone.
    }
  };

  const updateProfile = async (data) => {
    try {
      const response = await authAPI.updateProfile(data);
      const updatedUser = response.data;
      localStorage.setItem('user', JSON.stringify(updatedUser));
      setUser(updatedUser);
      return { success: true };
    } catch (err) {
      return { success: false, error: err.response?.data?.error || 'Profile update failed' };
    }
  };

  const value = {
    user,
    loading,
    error,
    login,
    register,
    adminRegister,
    adminLogin,
    logout,
    updateProfile,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};
