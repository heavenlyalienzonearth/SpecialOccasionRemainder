package com.specialoccasion.reminder.ui.auth

import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.specialoccasion.reminder.databinding.ActivityForgotPasswordBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ForgotPasswordActivity : AppCompatActivity() {

    private lateinit var binding: ActivityForgotPasswordBinding
    private val viewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnSendRecovery.setOnClickListener {
            val email = binding.etEmail.text?.toString().orEmpty().trim()
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                binding.etEmail.error = "Enter a valid email"
                return@setOnClickListener
            }
            viewModel.forgotPassword(email)
        }

        viewModel.state.observe(this) { state ->
            when (state) {
                is AuthUiState.Idle -> {
                    binding.progressBar.visibility = View.GONE
                    binding.btnSendRecovery.isEnabled = true
                }
                is AuthUiState.Loading -> {
                    binding.progressBar.visibility = View.VISIBLE
                    binding.btnSendRecovery.isEnabled = false
                }
                is AuthUiState.Success -> {
                    binding.progressBar.visibility = View.GONE
                    binding.btnSendRecovery.isEnabled = true
                    Toast.makeText(this, state.message, Toast.LENGTH_LONG).show()
                    finish()
                }
                is AuthUiState.Error -> {
                    binding.progressBar.visibility = View.GONE
                    binding.btnSendRecovery.isEnabled = true
                    Toast.makeText(this, state.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
