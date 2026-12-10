export const authEndpoints = {
  register: "/auth/register",
  sendRegisterOtp: "/auth/register/otp",
  login: "/auth/login",
  refresh: "/auth/refresh",
  logout: "/auth/logout",
  me: "/users/me",
} as const
