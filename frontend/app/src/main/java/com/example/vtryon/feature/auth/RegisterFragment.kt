package com.example.vtryon.feature.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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

class RegisterFragment : Fragment() {

    private var _binding: FragmentRegisterBinding? = null
    private val binding get() = _binding!!

    private val viewModel: RegisterViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val app = requireActivity().application as TryOnApplication
                return RegisterViewModel(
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

        binding.btnCreateAccount.setOnClickListener {
            viewModel.onEvent(RegisterUiEvent.CreateAccountClicked)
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
        binding.btnCreateAccount.setLoading(state.isLoading)
        binding.btnCreateAccount.setText(if (state.isLoading) "Creating Account..." else "Create Account")

        if (state.error != null) {
            binding.tvError.visibility = View.VISIBLE
            binding.tvError.text = when (val err = state.error) {
                is AppError.ServerMessage -> err.message
                is AppError.Unauthorized -> "Registration failed. Please check your details."
                is AppError.NetworkUnavailable -> "Network unreachable. Check your connection."
                is AppError.Timeout -> "Request timed out. Please try again."
                is AppError.ServerUnavailable -> "Server is temporarily unavailable."
                else -> "Could not create account. Please try again."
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
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
