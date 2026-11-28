import React, { useRef, useState } from "react";
import { useNavigate, Link, useLocation } from "react-router-dom";
import { FiEye, FiEyeOff, FiMoon, FiPlay, FiSun } from "react-icons/fi";
import { handleApiError } from "../../../api/errors/handleApiError";
import Logo from "../../../components/common/Logo";
import { useTheme } from "../../../context/ThemeContext";
import { useAuth } from "../../../context/AuthContext";
import { isBlockedError } from "../../../api/errors/isBlockedError";
import BlockedNotice from "../../../components/common/BlockedNotice";
import { safeReturnPath } from "../../../utils/authRedirect";

// Public demo account (a plain guest). Set both in .env to show the button.
const DEMO = {
  email: import.meta.env.VITE_DEMO_EMAIL ?? "",
  password: import.meta.env.VITE_DEMO_PASSWORD ?? "",
};
const HAS_DEMO = Boolean(DEMO.email && DEMO.password);

/* ---------- Login ---------- */

const Login = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const { loginUser } = useAuth(); // to handle login
  const { isDark, toggleTheme } = useTheme();
  const [formData, setFormData] = useState({
    email: "",
    password: "",
    rememberMe: false, // never saved: starts unticked every time
  });
  const [errors, setErrors] = useState({});
  const [showPassword, setShowPassword] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [blockedMessage, setBlockedMessage] = useState(null);
  const submitRef = useRef(null);

  const validateForm = () => {
    const newErrors = {};
    if (!formData.email) {
      newErrors.email = "Email is required";
    } else if (!/\S+@\S+\.\S+/.test(formData.email)) {
      newErrors.email = "Email is invalid";
    }
    if (!formData.password) {
      newErrors.password = "Password is required";
    }
    return newErrors;
  };

  const handleChange = (e) => {
    const { name, value, type, checked } = e.target;
    setFormData((prev) => ({
      ...prev,
      [name]: type === "checkbox" ? checked : value,
    }));
    if (errors[name]) {
      setErrors((prev) => ({
        ...prev,
        [name]: "",
      }));
    }
  };

  // Fills the form only; the visitor still presses Log in.
  // Remember me stays off: the demo is often used on shared machines.
  const fillDemo = () => {
    setFormData({
      email: DEMO.email,
      password: DEMO.password,
      rememberMe: false,
    });
    setErrors({});
    setBlockedMessage(null);
    submitRef.current?.focus(); // Enter now logs in
  };

  // Keep the query string too (e.g. the dates picked on a listing)
  const from = safeReturnPath(location.state?.from);
  const handleSubmit = async (e) => {
    e.preventDefault();
    setBlockedMessage(null); // clear the notice on every new attempt

    const validationErrors = validateForm();
    if (Object.keys(validationErrors).length === 0) {
      setIsLoading(true);
      setErrors({});
      try {
        const result = await loginUser(
          formData.email,
          formData.password,
          formData.rememberMe,
        );

        if (result.success) {
          navigate(from, { replace: true }); //Navigate after login complete
        } else if (isBlockedError(result.error)) {
          // blocked account: show the notice (reason + support email) instead of a plain error line
          setBlockedMessage(result.error.response?.data?.message || "");
        } else {
          setErrors({ api: handleApiError(result.error, "login") });
        }
      } finally {
        setIsLoading(false);
      }
    } else {
      setErrors(validationErrors);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center p-6 relative overflow-hidden transition-colors duration-500 bg-bg">
      {/* ambient glow */}
      <div className="pointer-events-none absolute -top-32 -right-24 w-96 h-96 rounded-full blur-3xl opacity-30 transition-colors duration-500 bg-primary" />
      <div className="pointer-events-none absolute -bottom-32 -left-24 w-96 h-96 rounded-full blur-3xl opacity-20 transition-colors duration-500 bg-danger" />

      {/* Blinkstay logo, top-left */}
      <Link to={"/"}>
        <Logo isDark={isDark} positioning={"absolute top-6 left-6 z-10"} />
      </Link>

      {/* dark mode toggle */}
      <button
        type="button"
        onClick={toggleTheme}
        aria-label="Toggle dark mode"
        className="absolute top-6 right-6 flex items-center w-14 h-8 rounded-full p-1 transition-colors duration-300 z-10 bg-border"
      >
        <span
          className="flex items-center justify-center w-6 h-6 rounded-full shadow-md transition-transform duration-300 bg-primary"
          style={{ transform: isDark ? "translateX(24px)" : "translateX(0)" }}
        >
          {isDark ? (
            <FiMoon className="w-3.5 h-3.5 text-white" />
          ) : (
            <FiSun className="w-3.5 h-3.5 text-white" />
          )}
        </span>
      </button>

      <div className="relative z-10 rounded-3xl shadow-2xl max-w-md w-full p-8 sm:p-10 transition-colors duration-500 bg-surface border border-border">
        <div className="mb-8">
          <h1 className="font-display text-3xl sm:text-4xl mb-2 text-text">
            Welcome back
          </h1>
          <p className="font-body text-sm text-subtext">
            Log in to pick up where you left off.
          </p>
        </div>

        {blockedMessage !== null && (
          <div className="mb-5">
            <BlockedNotice message={blockedMessage} />
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-5 font-body">
          <div>
            <label
              htmlFor="email"
              className="block text-sm font-medium mb-1.5 text-text"
            >
              Email address
            </label>
            <input
              id="email"
              type="email"
              name="email"
              value={formData.email}
              onChange={handleChange}
              placeholder="you@example.com"
              className={`w-full px-4 py-2.5 rounded-lg text-sm outline-none transition-all duration-200 focus:ring-2 focus:ring-primary/30 bg-input text-text border ${
                errors.email ? "border-danger" : "border-border"
              }`}
            />
            {errors.email && (
              <p className="text-xs mt-1.5 text-danger">{errors.email}</p>
            )}
          </div>

          <div>
            <div className="flex items-center justify-between mb-1.5">
              <label
                htmlFor="password"
                className="text-sm font-medium text-text"
              >
                Password
              </label>
              <Link
                to="/forgot-password"
                className="text-xs font-medium hover:underline text-primary"
              >
                Forgot password?
              </Link>
            </div>
            <div className="relative">
              <input
                id="password"
                type={showPassword ? "text" : "password"}
                name="password"
                value={formData.password}
                onChange={handleChange}
                placeholder="Enter your password"
                className={`w-full px-4 py-2.5 pr-11 rounded-lg text-sm outline-none transition-all duration-200 focus:ring-2 focus:ring-primary/30 bg-input text-text border ${
                  errors.password ? "border-danger" : "border-border"
                }`}
              />
              <button
                type="button"
                onClick={() => setShowPassword(!showPassword)}
                aria-label={showPassword ? "Hide password" : "Show password"}
                className="absolute right-3 top-1/2 -translate-y-1/2 text-subtext"
              >
                {showPassword ? (
                  <FiEyeOff className="w-4.5 h-4.5" />
                ) : (
                  <FiEye className="w-4.5 h-4.5" />
                )}
              </button>
            </div>
            {errors.password && (
              <p className="text-xs mt-1.5 text-danger">{errors.password}</p>
            )}
          </div>

          {/* Keep me logged in */}
          <div>
            <div className="flex items-center gap-2.5">
              <input
                id="rememberMe"
                type="checkbox"
                name="rememberMe"
                checked={formData.rememberMe}
                onChange={handleChange}
                aria-describedby="rememberMe-hint"
                className="h-4 w-4 shrink-0 cursor-pointer rounded border-border bg-input accent-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
              />
              <label
                htmlFor="rememberMe"
                className="cursor-pointer select-none text-sm font-medium text-text"
              >
                Keep me logged in
              </label>
            </div>
            <p id="rememberMe-hint" className="mt-1 pl-6.5 text-xs text-subtext">
              Don't tick this on a shared or public computer.
            </p>
          </div>

          {errors.api && (
            <p className="text-sm text-center text-danger">{errors.api}</p>
          )}

          <button
            ref={submitRef}
            type="submit"
            disabled={isLoading}
            className="w-full cursor-pointer py-3 rounded-full text-sm font-semibold transition-colors duration-200 disabled:opacity-50 disabled:cursor-not-allowed bg-primary! hover:bg-primary-hover! text-on-primary"
          >
            {isLoading ? "Logging in…" : "Log in"}
          </button>
        </form>

        {HAS_DEMO && (
          <div className="mt-5 rounded-xl border border-dashed border-primary/40 bg-primary/5 p-4 font-body">
            <p className="text-sm font-semibold text-text">
              Just looking around?
            </p>
            <p className="mt-0.5 text-xs text-subtext">
              Fill the form with a demo guest account, then press Log in.
            </p>
            <button
              type="button"
              onClick={fillDemo}
              disabled={isLoading}
              className="mt-3 inline-flex w-full cursor-pointer items-center justify-center gap-2 rounded-full border border-primary/50 bg-surface py-2.5 text-sm font-semibold text-primary transition-colors hover:bg-primary/10 disabled:cursor-not-allowed disabled:opacity-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"
            >
              <FiPlay className="h-4 w-4" aria-hidden="true" />
              Use demo account
            </button>
          </div>
        )}

        <p className="text-center text-sm mt-6 font-body text-subtext">
          Don't have an account?{" "}
          <Link
            to="/signup"
            className="font-semibold hover:underline text-primary"
          >
            Sign up
          </Link>
        </p>
      </div>
    </div>
  );
};

export default Login;