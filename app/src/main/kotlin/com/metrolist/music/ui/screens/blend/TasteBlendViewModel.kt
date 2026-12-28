/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.blend

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.music.blend.TasteBlendRepository
import com.metrolist.music.blend.TasteCode
import com.metrolist.music.blend.TasteProfile
import com.metrolist.music.constants.ListenTogetherUsernameKey
import com.metrolist.music.ui.screens.wrapped.WrapRepository
import com.metrolist.music.utils.reportException
import com.metrolist.music.utils.safeDataStoreEdit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface MyCodeState {
    data object Loading : MyCodeState

    data object NeedsName : MyCodeState

    data object NoHistory : MyCodeState

    data class Ready(
        val profile: TasteProfile,
    ) : MyCodeState
}

@HiltViewModel
class TasteBlendViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val repository: TasteBlendRepository,
) : ViewModel() {
    private val _myCode = MutableStateFlow<MyCodeState>(MyCodeState.Loading)
    val myCode: StateFlow<MyCodeState> = _myCode

    private val _working = MutableStateFlow(false)
    val working: StateFlow<Boolean> = _working

    /** The outcome of the last scanned or pasted code; cleared once the screen has handled it. */
    private val _result = MutableStateFlow<TasteBlendRepository.Result?>(null)
    val result: StateFlow<TasteBlendRepository.Result?> = _result

    init {
        loadMyCode()
    }

    private fun loadMyCode() {
        viewModelScope.launch {
            _myCode.value =
                when {
                    repository.myName().isBlank() -> MyCodeState.NeedsName
                    else ->
                        repository.myProfile()?.let { MyCodeState.Ready(it.copy(avatar = repository.myAvatar())) }
                            ?: MyCodeState.NoHistory
                }
        }
    }

    fun setName(name: String) {
        if (name.isBlank()) return
        _myCode.value = MyCodeState.Loading
        viewModelScope.launch {
            context.safeDataStoreEdit { it[ListenTogetherUsernameKey] = name.trim() }
            loadMyCode()
        }
    }

    fun friendNameOf(code: String): String? = TasteCode.parse(code)?.name

    fun blend(text: String) {
        if (_working.value) return
        _working.value = true
        _result.value = null
        viewModelScope.launch {
            _result.value =
                try {
                    repository.blend(text)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    reportException(e)
                    TasteBlendRepository.Result.Offline
                } finally {
                    _working.value = false
                }
        }
    }

    fun clearResult() {
        _result.value = null
    }
}

/** The story's songs start at the same moments Wrap uses. */
@HiltViewModel
class BlendStoryViewModel
@Inject
constructor(
    val wrapRepository: WrapRepository,
) : ViewModel()
