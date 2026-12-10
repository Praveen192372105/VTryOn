package com.example.vtryon.feature.auth

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import com.example.vtryon.R
import com.example.vtryon.app.TryOnApplication
import com.example.vtryon.app.navigation.safeNavigate
import com.example.vtryon.core.common.error.AppError
import com.example.vtryon.core.util.collectWithLifecycle
import com.example.vtryon.databinding.FragmentRegisterBinding
import com.example.vtryon.domain.usecase.auth.RegisterUseCase
import com.example.vtryon.domain.usecase.auth.SendRegisterOtpUseCase

class RegisterFragment : Fragment() {

    private var _binding: FragmentRegisterBinding? = null
    private val binding get() = _binding!!

    private val viewModel: RegisterViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = requireActivity().application as TryOnApplication
                return RegisterViewModel(
                    sendRegisterOtpUseCase = SendRegisterOtpUseCase(app.authRepository),
                    registerUseCase = RegisterUseCase(app.authRepository)
                ) as T
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRegisterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.inputOtp.editText.inputType = InputType.TYPE_CLASS_NUMBER
        setupListeners()
        observeState()
        observeEffects()
    }

    private fun setupListeners() {
        binding.inputName.editText.doAfterTextChanged { text ->
            viewModel.onEvent(RegisterUiEvent.NameChanged(text?.toString().orEmpty()))
        }
        binding.inputEmail.editText.doAfterTextChanged { text ->
            viewModel.onEvent(RegisterUiEvent.EmailChanged(text?.toString().orEmpty()))
        }
        binding.inputPassword.editText.doAfterTextChanged { text ->
            viewModel.onEvent(RegisterUiEvent.PasswordChanged(text?.toString().orEmpty()))
        }
        binding.inputConfirmPassword.editText.doAfterTextChanged { text ->
            viewModel.onEvent(RegisterUiEvent.ConfirmPasswordChanged(text?.toString().orEmpty()))
        }
        binding.inputOtp.editText.doAfterTextChanged { text ->
            viewModel.onEvent(RegisterUiEvent.OtpChanged(text?.toString().orEmpty()))
        }

        binding.btnSendOtp.setOnClickListener {
            viewModel.onEvent(RegisterUiEvent.SendOtpClicked)
        }
        binding.btnVerifyRegister.setOnClickListener {
            viewModel.onEvent(RegisterUiEvent.VerifyAndRegisterClicked)
        }
        binding.btnResendOtp.setOnClickListener {
            viewModel.onEvent(RegisterUiEvent.ResendOtpClicked)
        }
        binding.btnChangeEmail.setOnClickListener {
            viewModel.onEvent(RegisterUiEvent.ChangeEmailClicked)
        }
        binding.btnBackToLogin.setOnClickListener {
            findNavController().popBackStack()
        }
    }

    private fun observeState() {
        viewModel.uiState.collectWithLifecycle(viewLifecycleOwner) { state ->
            render(state)
        }
    }

    private fun render(state: RegisterUiState) {
        val isOtpStep = state.step == RegisterStep.OTP
        binding.detailsGroup.visibility = if (isOtpStep) View.GONE else View.VISIBLE
        binding.otpGroup.visibility = if (isOtpStep) View.VISIBLE else View.GONE

        binding.tvRegisterTitle.text = if (isOtpStep) "Verify Your Email" else "Create Account"
        binding.tvRegisterSubtitle.text = if (isOtpStep) {
            "Enter the 6-digit verification code sent to ${state.email.trim()}."
        } else {
            "Verify your email with a 6-digit code to create your fitting room."
        }

        binding.btnSendOtp.setLoading(state.isLoading && !isOtpStep)
        binding.btnSendOtp.setText(if (state.isLoading && !isOtpStep) "Sending Code..." else "Send Verification Code")

        binding.btnVerifyRegister.setLoading(state.isLoading && isOtpStep)
        binding.btnVerifyRegister.setText(
            if (state.isLoading && isOtpStep) "Verifying..." else "Verify & Create Account"
        )

        binding.btnResendOtp.isEnabled = !state.isLoading && state.resendSecondsRemaining == 0
        binding.btnResendOtp.setText(
            if (state.resendSecondsRemaining > 0) {
                "Resend in ${state.resendSecondsRemaining}s"
            } else {
                "Resend Code"
            }
        )

        if (state.error != null) {
            binding.tvError.visibility = View.VISIBLE
            binding.tvError.text = when (val err = state.error) {
                is AppError.ServerMessage -> err.message
                is AppError.Unauthorized -> "Verification failed. Please check your details."
                is AppError.NetworkUnavailable -> "Network unreachable. Check your connection."
                is AppError.Timeout -> "Request timed out. Please try again."
                is AppError.ServerUnavailable -> "Email or server service is temporarily unavailable."
                else -> "Could not complete registration. Please try again."
            }
        } else {
            binding.tvError.visibility = View.GONE
        }
    }

    private fun observeEffects() {
        viewModel.effect.collectWithLifecycle(viewLifecycleOwner) { effect ->
            when (effect) {
                is RegisterUiEffect.NavigateToWorkspace -> {
                    findNavController().safeNavigate(R.id.action_register_to_workspace)
                }
                is RegisterUiEffect.ShowToast -> {
                    Toast.makeText(requireContext(), effect.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
