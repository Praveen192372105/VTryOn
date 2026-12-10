import { useEffect, useState, type FormEvent } from "react"
import { useForm } from "react-hook-form"
import { zodResolver } from "@hookform/resolvers/zod"
import { Link, useNavigate, useLocation, useSearchParams } from "react-router-dom"
import { motion } from "motion/react"
import { HugeiconsIcon } from "@hugeicons/react"
import { Loading03Icon } from "@hugeicons/core-free-icons"
import { registerFormSchema, type RegisterFormInput } from "../schemas"
import { sendRegisterOtp } from "../api"
import { useAuth } from "../use-auth"
import { applyServerValidationErrors, type ContextualFormError } from "../../../lib/forms"
import { AuthBrand } from "./auth-brand"
import { PasswordField } from "./password-field"
import { AuthFormError } from "./auth-form-error"
import { Button } from "../../../components/ui/button"
import { Input } from "../../../components/ui/input"
import { InputOTP, InputOTPGroup, InputOTPSlot } from "../../../components/ui/input-otp"
import { Label } from "../../../components/ui/label"
import { ROUTES } from "../../../app/route-paths"
import { getSafeRedirectTarget } from "../../../lib/auth/safe-redirect"
import { useReducedMotion } from "../../../hooks/use-reduced-motion"

export function RegisterForm() {
  const { register: registerAuth } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [searchParams] = useSearchParams()
  const prefersReduced = useReducedMotion()

  const [step, setStep] = useState<"details" | "otp">("details")
  const [pendingAccount, setPendingAccount] = useState<RegisterFormInput | null>(null)
  const [otpCode, setOtpCode] = useState("")
  const [otpError, setOtpError] = useState<string | null>(null)
  const [resendCooldown, setResendCooldown] = useState(0)
  const [isSendingOtp, setIsSendingOtp] = useState(false)
  const [isVerifyingOtp, setIsVerifyingOtp] = useState(false)
  const [serverError, setServerError] = useState<ContextualFormError | null>(null)

  const candidateReturnTo =
    searchParams.get("returnTo") ||
    (location.state as { returnTo?: string } | null)?.returnTo
  const returnTo = getSafeRedirectTarget(candidateReturnTo, ROUTES.app.studio)

  useEffect(() => {
    if (resendCooldown <= 0) return
    const timer = window.setInterval(() => {
      setResendCooldown((prev) => (prev <= 1 ? 0 : prev - 1))
    }, 1000)
    return () => window.clearInterval(timer)
  }, [resendCooldown])

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<RegisterFormInput>({
    resolver: zodResolver(registerFormSchema),
    defaultValues: {
      name: "",
      email: "",
      password: "",
      confirmPassword: "",
    },
  })

  const requestOtpForAccount = async (data: RegisterFormInput) => {
    setServerError(null)
    setOtpError(null)
    setIsSendingOtp(true)
    try {
      const response = await sendRegisterOtp({
        name: data.name,
        email: data.email,
      })
      setPendingAccount({
        ...data,
        email: response.email || data.email,
      })
      setOtpCode("")
      setResendCooldown(response.resend_after_seconds || 60)
      setStep("otp")
    } catch (err) {
      const { contextualError } = applyServerValidationErrors(
        setError,
        err,
        ["name", "email", "password", "confirmPassword"],
        "We couldn't send a verification code right now. Please try again."
      )
      setServerError(contextualError)
    } finally {
      setIsSendingOtp(false)
    }
  }

  const onSubmitDetails = async (data: RegisterFormInput) => {
    await requestOtpForAccount(data)
  }

  const onSubmitOtp = async (event: FormEvent) => {
    event.preventDefault()
    if (!pendingAccount) return

    const cleanedOtp = otpCode.trim()
    if (cleanedOtp.length !== 6 || !/^\d{6}$/.test(cleanedOtp)) {
      setOtpError("Enter the 6-digit verification code sent to your email.")
      return
    }

    setServerError(null)
    setOtpError(null)
    setIsVerifyingOtp(true)
    try {
      await registerAuth({
        name: pendingAccount.name,
        email: pendingAccount.email,
        password: pendingAccount.password,
        otp: cleanedOtp,
      })
      navigate(returnTo, { replace: true })
    } catch (err) {
      const { contextualError } = applyServerValidationErrors(
        setError,
        err,
        ["name", "email", "password", "confirmPassword"],
        "We couldn't verify that code right now. Please try again."
      )
      setServerError(contextualError)
    } finally {
      setIsVerifyingOtp(false)
    }
  }

  const isBusy = isSubmitting || isSendingOtp || isVerifyingOtp

  const loginLink =
    returnTo && returnTo !== ROUTES.app.studio
      ? `${ROUTES.auth.login}?returnTo=${encodeURIComponent(returnTo)}`
      : ROUTES.auth.login

  return (
    <motion.div
      initial={prefersReduced ? false : { opacity: 0, y: 12, scale: 0.99 }}
      animate={{ opacity: 1, y: 0, scale: 1 }}
      transition={{ duration: 0.35, ease: "easeOut" }}
      className="w-full max-w-[460px] mx-auto p-5 sm:p-8 rounded-2xl sm:rounded-3xl border border-border bg-card/80 backdrop-blur-md shadow-2xl space-y-5 sm:space-y-6 auth-card-compact premium-auth-card text-card-foreground"
    >
      {/* Brand & Editorial Heading */}
      <div className="space-y-3 text-center auth-card-intro">
        <AuthBrand />

        <div className="space-y-1">
          <span className="text-[11px] font-mono tracking-widest text-muted-foreground uppercase block">
            {step === "details" ? "BEGIN YOUR FITTING ROOM" : "VERIFY YOUR EMAIL"}
          </span>
          <h1 className="text-2xl sm:text-3xl font-light tracking-tight text-foreground">
            {step === "details" ? "Create your fitting room" : "Enter verification code"}
          </h1>
        </div>

        <p className="text-xs sm:text-sm text-muted-foreground max-w-sm mx-auto leading-relaxed">
          {step === "details"
            ? "Create your space to explore outfits, preview new looks, and save what feels right."
            : `We sent a 6-digit verification code to ${pendingAccount?.email ?? "your email"}.`}
        </p>
      </div>

      {/* Form-Level Server Error */}
      <AuthFormError
        message={serverError?.message}
        requestId={serverError?.requestId}
        retryAfterSeconds={serverError?.retryAfterSeconds}
      />

      {step === "details" ? (
        /* Register Details Form */
        <form onSubmit={handleSubmit(onSubmitDetails)} className="space-y-4" noValidate>
          <div className="space-y-1.5">
            <Label htmlFor="name" className="text-xs font-medium text-foreground">
              Full name
            </Label>
            <Input
              id="name"
              type="text"
              placeholder="Jane Doe"
              autoComplete="name"
              disabled={isBusy}
              aria-invalid={!!errors.name}
              aria-describedby={errors.name ? "name-error" : undefined}
              className="bg-surface-subtle border-border text-foreground placeholder:text-muted-foreground focus:border-ring h-11 text-sm"
              {...register("name")}
            />
            {errors.name && (
              <p id="name-error" className="text-xs text-danger">
                {errors.name.message}
              </p>
            )}
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="email" className="text-xs font-medium text-foreground">
              Email address
            </Label>
            <Input
              id="email"
              type="email"
              placeholder="you@example.com"
              autoComplete="email"
              disabled={isBusy}
              aria-invalid={!!errors.email}
              aria-describedby={errors.email ? "email-error" : undefined}
              className="bg-surface-subtle border-border text-foreground placeholder:text-muted-foreground focus:border-ring h-11 text-sm"
              {...register("email")}
            />
            {errors.email && (
              <p id="email-error" className="text-xs text-danger">
                {errors.email.message}
              </p>
            )}
          </div>

          <PasswordField
            id="password"
            label="Password"
            placeholder="••••••••"
            autoComplete="new-password"
            disabled={isBusy}
            helperText="Use at least 8 characters with uppercase, lowercase, a number, and a special character"
            error={errors.password?.message}
            {...register("password")}
          />

          <PasswordField
            id="confirmPassword"
            label="Confirm password"
            placeholder="••••••••"
            autoComplete="new-password"
            disabled={isBusy}
            error={errors.confirmPassword?.message}
            {...register("confirmPassword")}
          />

          <Button
            type="submit"
            disabled={isBusy}
            className="w-full font-medium h-11 text-sm gap-2 mt-2"
          >
            {isBusy ? (
              <>
                <HugeiconsIcon icon={Loading03Icon} className="size-4 animate-spin" />
                <span>Sending code…</span>
              </>
            ) : (
              <span>Send verification code</span>
            )}
          </Button>
        </form>
      ) : (
        /* Email OTP Verification Step */
        <form onSubmit={onSubmitOtp} className="space-y-5" noValidate>
          <div className="space-y-2">
            <Label htmlFor="register-otp" className="text-xs font-medium text-foreground block text-center">
              6-digit verification code
            </Label>
            <div className="flex justify-center">
              <InputOTP
                id="register-otp"
                maxLength={6}
                value={otpCode}
                onChange={(val) => {
                  setOtpCode(val.replace(/\D/g, ""))
                  setOtpError(null)
                }}
                disabled={isBusy}
                aria-invalid={!!otpError}
              >
                <InputOTPGroup>
                  <InputOTPSlot index={0} className="h-11 w-11 text-base font-medium" />
                  <InputOTPSlot index={1} className="h-11 w-11 text-base font-medium" />
                  <InputOTPSlot index={2} className="h-11 w-11 text-base font-medium" />
                  <InputOTPSlot index={3} className="h-11 w-11 text-base font-medium" />
                  <InputOTPSlot index={4} className="h-11 w-11 text-base font-medium" />
                  <InputOTPSlot index={5} className="h-11 w-11 text-base font-medium" />
                </InputOTPGroup>
              </InputOTP>
            </div>
            {otpError && (
              <p className="text-xs text-danger text-center">{otpError}</p>
            )}
          </div>

          <Button
            type="submit"
            disabled={isBusy}
            className="w-full font-medium h-11 text-sm gap-2"
          >
            {isVerifyingOtp ? (
              <>
                <HugeiconsIcon icon={Loading03Icon} className="size-4 animate-spin" />
                <span>Verifying & creating account…</span>
              </>
            ) : (
              <span>Verify & create account</span>
            )}
          </Button>

          <div className="flex items-center justify-between text-xs text-muted-foreground">
            <button
              type="button"
              disabled={isBusy}
              onClick={() => {
                setServerError(null)
                setOtpError(null)
                setStep("details")
              }}
              className="hover:text-foreground underline-offset-4 hover:underline transition-colors disabled:opacity-50"
            >
              Change email
            </button>

            <button
              type="button"
              disabled={isBusy || resendCooldown > 0 || !pendingAccount}
              onClick={() => pendingAccount && requestOtpForAccount(pendingAccount)}
              className="text-foreground hover:underline underline-offset-4 font-medium transition-colors disabled:opacity-50 disabled:no-underline"
            >
              {resendCooldown > 0 ? `Resend code in ${resendCooldown}s` : "Resend code"}
            </button>
          </div>
        </form>
      )}

      {/* Secondary Navigation */}
      <div className="text-center text-xs text-muted-foreground pt-2 border-t border-border/80 auth-switch">
        Already have an account?{" "}
        <Link
          to={loginLink}
          className="text-foreground hover:underline underline-offset-4 font-medium transition-colors"
        >
          Sign in
        </Link>
      </div>
    </motion.div>
  )
}
