import { describe, it, expect, vi, beforeEach } from "vitest"
import { render, screen, fireEvent, waitFor } from "@testing-library/react"
import { MemoryRouter } from "react-router-dom"
import { RegisterForm } from "../components/register-form"

const { mockRegister, mockSendRegisterOtp } = vi.hoisted(() => ({
  mockRegister: vi.fn(),
  mockSendRegisterOtp: vi.fn(),
}))

vi.mock("../use-auth", () => ({
  useAuth: () => ({
    register: mockRegister,
  }),
}))

vi.mock("../api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("../api")>()
  return {
    ...actual,
    sendRegisterOtp: mockSendRegisterOtp,
  }
})

describe("RegisterForm OTP flow", () => {
  beforeEach(() => {
    mockRegister.mockReset()
    mockSendRegisterOtp.mockReset()
  })

  it("sends OTP first and then registers with the entered 6-digit OTP", async () => {
    mockSendRegisterOtp.mockResolvedValueOnce({
      email: "jane@example.com",
      expires_in_seconds: 600,
      resend_after_seconds: 60,
      message: "Verification code sent to jane@example.com.",
    })
    mockRegister.mockResolvedValueOnce({
      user: { id: "usr_1", name: "Jane Doe", email: "jane@example.com" },
      tokens: { access_token: "a", refresh_token: "r", token_type: "bearer" },
      access_token: "a",
      refresh_token: "r",
    })

    render(
      <MemoryRouter>
        <RegisterForm />
      </MemoryRouter>
    )

    fireEvent.change(screen.getByLabelText(/Full name/i), { target: { value: "Jane Doe" } })
    fireEvent.change(screen.getByLabelText(/Email address/i), { target: { value: "jane@example.com" } })
    fireEvent.change(screen.getByLabelText(/^Password$/i), { target: { value: "Password123!" } })
    fireEvent.change(screen.getByLabelText(/Confirm password/i), { target: { value: "Password123!" } })

    fireEvent.click(screen.getByRole("button", { name: /Send verification code/i }))

    await waitFor(() => {
      expect(mockSendRegisterOtp).toHaveBeenCalledWith({
        name: "Jane Doe",
        email: "jane@example.com",
      })
    })

    expect(await screen.findByText(/Enter verification code/i)).toBeInTheDocument()

    const otpInput = screen.getByLabelText(/6-digit verification code/i)
    fireEvent.change(otpInput, { target: { value: "123456" } })
    fireEvent.click(screen.getByRole("button", { name: /Verify & create account/i }))

    await waitFor(() => {
      expect(mockRegister).toHaveBeenCalledWith({
        name: "Jane Doe",
        email: "jane@example.com",
        password: "Password123!",
        otp: "123456",
      })
    })
  })
})
