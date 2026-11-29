package com.happyfamily.jichulnote.ui

import android.app.Application
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.happyfamily.jichulnote.engine.Engine
import com.happyfamily.jichulnote.engine.SmsScan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

enum class Page { MERGED, RULES, MRULES, SENDERS, APPS }

class MainVm(app: Application) : AndroidViewModel(app) {
    var onboarded by mutableStateOf(Engine.onboarded)
    var step by mutableIntStateOf(0)
    var tab by mutableIntStateOf(0)
    val pages = mutableStateListOf<Page>()
    var histFilter by mutableIntStateOf(0)
    var month by mutableStateOf(YearMonth.now())
    var expandedTx by mutableStateOf<Long?>(null)
    var showExit by mutableStateOf(false)
    var addSheet by mutableStateOf<AddDraft?>(null)
    var ruleFocus by mutableStateOf<Long?>(null)
    val snack = SnackbarHostState()

    // 처음 불러오기 진행 상태
    var survey by mutableStateOf<SmsScan.Progress?>(null)
    var surveyDone by mutableStateOf(false)
    var deep by mutableStateOf(Triple(0, 0, 0))
    var deepDone by mutableStateOf(false)

    fun io(block: suspend () -> Unit) { viewModelScope.launch(Dispatchers.IO) { block() } }

    fun toast(msg: String) { viewModelScope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(msg, duration = SnackbarDuration.Short) } }

    fun undoable(msg: String, undo: () -> Unit) {
        viewModelScope.launch {
            snack.currentSnackbarData?.dismiss()
            val r = snack.showSnackbar(msg, actionLabel = "되돌리기", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) withContext(Dispatchers.IO) { undo() }
        }
    }

    fun startSurvey() {
        surveyDone = false; survey = null
        io { SmsScan.survey(getApplication()) { p -> survey = p }; surveyDone = true }
    }

    fun startDeep() {
        deepDone = false; deep = Triple(0, 0, 0)
        io { SmsScan.deepRead(getApplication()) { a, b, c -> deep = Triple(a, b, c) }; deepDone = true }
    }

    fun finishOnboarding() { Engine.onboarded = true; onboarded = true; tab = 0; pages.clear() }
    fun restartOnboarding() { onboarded = false; step = 0; pages.clear() }

    /** 뒤로가기: 열린 것 닫기 → 하위 화면 → 홈 → 종료 확인 */
    fun back(): Boolean {
        when {
            addSheet != null -> addSheet = null
            expandedTx != null -> expandedTx = null
            !onboarded && step > 0 -> step -= 1
            !onboarded -> showExit = true
            pages.isNotEmpty() -> pages.removeAt(pages.lastIndex)
            tab != 0 -> tab = 0
            else -> showExit = true
        }
        return true
    }
}

data class AddDraft(val rawId: Long? = null, val rawText: String? = null, val amount: String = "", val merchant: String = "", val type: String = "OUT")
