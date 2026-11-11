package com.safetrack.app.ui.screens.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.domain.model.Contact
import com.safetrack.app.domain.model.User
import com.safetrack.app.domain.repository.ContactDroits
import com.safetrack.app.domain.repository.ContactRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ContactsUiState(
    val contacts: List<Contact> = emptyList(),
    val protectedUsers: List<User> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val selectedTab: Int = 0 // 0: Mes contacts, 1: Je protège
)

@HiltViewModel
class ContactsViewModel @Inject constructor(
    private val contactRepository: ContactRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ContactsUiState())
    val uiState: StateFlow<ContactsUiState> = _uiState.asStateFlow()

    init {
        loadData()
    }

    fun loadData() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val contactsResult = contactRepository.getContacts()
            val protectedResult = contactRepository.getProtectedUsers()

            _uiState.value = _uiState.value.copy(
                isLoading = false,
                contacts = contactsResult.getOrNull() ?: emptyList(),
                protectedUsers = protectedResult.getOrNull() ?: emptyList(),
                errorMessage = contactsResult.exceptionOrNull()?.message
            )
        }
    }

    fun selectTab(index: Int) {
        _uiState.value = _uiState.value.copy(selectedTab = index)
    }

    fun addContact(nom: String, telephone: String, droits: ContactDroits, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val result = contactRepository.addContact(nom, telephone, droits)
            if (result.isSuccess) {
                loadData()
                onSuccess()
            } else {
                _uiState.value = _uiState.value.copy(
                    errorMessage = result.exceptionOrNull()?.message ?: "Erreur d'ajout"
                )
            }
        }
    }

    fun revokeContact(id: String) {
        viewModelScope.launch {
            val result = contactRepository.revokeContact(id)
            if (result.isSuccess) {
                loadData()
            }
        }
    }
}
