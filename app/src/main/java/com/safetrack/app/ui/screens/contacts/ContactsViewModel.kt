package com.safetrack.app.ui.screens.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.domain.model.Contact
import com.safetrack.app.domain.repository.ContactDroits
import com.safetrack.app.domain.repository.ContactRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ContactsUiState(
    val contacts: List<Contact> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

@HiltViewModel
class ContactsViewModel @Inject constructor(
    private val contactRepository: ContactRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ContactsUiState())
    val uiState: StateFlow<ContactsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            contactRepository.observeContacts().collectLatest { list ->
                _uiState.value = _uiState.value.copy(contacts = list, isLoading = false)
            }
        }
    }

    fun addContact(nom: String, telephone: String, droits: ContactDroits, onSuccess: () -> Unit) {
        viewModelScope.launch {
            contactRepository.addContact(nom, telephone, droits)
                .onSuccess { _uiState.value = _uiState.value.copy(errorMessage = null); onSuccess() }
                .onFailure { _uiState.value = _uiState.value.copy(errorMessage = it.message ?: "Erreur d'ajout") }
        }
    }

    fun updateContact(id: String, nom: String, telephone: String, droits: ContactDroits, onSuccess: () -> Unit) {
        viewModelScope.launch {
            contactRepository.updateContact(id, nom, telephone, droits)
                .onSuccess { _uiState.value = _uiState.value.copy(errorMessage = null); onSuccess() }
                .onFailure { _uiState.value = _uiState.value.copy(errorMessage = it.message ?: "Erreur de modification") }
        }
    }

    fun deleteContact(id: String) {
        viewModelScope.launch { contactRepository.deleteContact(id) }
    }

    fun toggleSuspended(contact: Contact) {
        viewModelScope.launch {
            contactRepository.setContactStatus(contact.id, if (contact.statut == "revoque") "actif" else "revoque")
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
}
