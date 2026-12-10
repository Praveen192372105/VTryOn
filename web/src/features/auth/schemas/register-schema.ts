import { z } from "zod"

export const registerSchema = z.object({
  name: z
    .string()
    .trim()
    .min(2, "Name must be at least 2 characters")
    .max(50, "Name must be at most 50 characters"),
  email: z.string().trim().min(1, "Email is required").email("Please enter a valid email address"),
  password: z
    .string()
    .min(8, "Password must be at least 8 characters")
    .max(100, "Password must be at most 100 characters")
    .refine((val) => /[a-z]/.test(val), "Password must include at least one lowercase letter")
    .refine((val) => /[A-Z]/.test(val), "Password must include at least one uppercase letter")
    .refine((val) => /[0-9]/.test(val), "Password must include at least one number")
    .refine((val) => /[^A-Za-z0-9]/.test(val), "Password must include at least one special character"),
})

export type RegisterFormData = z.infer<typeof registerSchema>

export const registerFormSchema = registerSchema
  .extend({
    confirmPassword: z.string().min(1, "Please confirm your password"),
  })
  .refine((data) => data.password === data.confirmPassword, {
    message: "Passwords do not match",
    path: ["confirmPassword"],
  })

export type RegisterFormInput = z.infer<typeof registerFormSchema>
