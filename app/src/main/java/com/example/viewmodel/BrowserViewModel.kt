package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.database.TabDao
import com.example.database.TabEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class BrowserViewModel(private val tabDao: TabDao) : ViewModel() {
    private val _tabs = MutableStateFlow<List<TabEntity>>(emptyList())
    val tabs: StateFlow<List<TabEntity>> = _tabs

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId

    init {
        loadTabs()
    }

    private fun loadTabs() {
        viewModelScope.launch {
            val savedTabs = tabDao.getAllTabs()
            _tabs.value = savedTabs
            if (savedTabs.isNotEmpty()) {
                _activeTabId.value = savedTabs.first().id
            }
        }
    }

    fun addTab(url: String, title: String, isIncognito: Boolean) {
        val newTab = TabEntity(
            id = UUID.randomUUID().toString(),
            url = url,
            title = title,
            isIncognito = isIncognito
        )
        viewModelScope.launch {
            tabDao.insert(newTab)
            val currentList = _tabs.value.toMutableList()
            currentList.add(newTab)
            _tabs.value = currentList
            _activeTabId.value = newTab.id
        }
    }

    fun removeTab(id: String) {
        viewModelScope.launch {
            tabDao.deleteById(id)
            val currentList = _tabs.value.toMutableList()
            currentList.removeAll { it.id == id }
            _tabs.value = currentList
            if (_activeTabId.value == id) {
                _activeTabId.value = currentList.firstOrNull()?.id
            }
        }
    }

    fun updateTabScroll(id: String, scrollX: Int, scrollY: Int) {
        viewModelScope.launch {
            val currentList = _tabs.value.toMutableList()
            val index = currentList.indexOfFirst { it.id == id }
            if (index != -1) {
                val updatedTab = currentList[index].copy(scrollX = scrollX, scrollY = scrollY)
                currentList[index] = updatedTab
                _tabs.value = currentList
                tabDao.insert(updatedTab)
            }
        }
    }

    fun updateTabInfo(id: String, url: String, title: String) {
        viewModelScope.launch {
            val currentList = _tabs.value.toMutableList()
            val index = currentList.indexOfFirst { it.id == id }
            if (index != -1) {
                val updatedTab = currentList[index].copy(url = url, title = title)
                currentList[index] = updatedTab
                _tabs.value = currentList
                tabDao.insert(updatedTab)
            }
        }
    }

    fun setActiveTab(id: String) {
        _activeTabId.value = id
    }
}
