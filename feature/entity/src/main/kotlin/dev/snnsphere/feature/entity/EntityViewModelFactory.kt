package dev.snnsphere.feature.entity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import dev.snnsphere.domain.SimulationController

class EntityViewModelFactory(
    private val controller: SimulationController,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(EntityViewModel::class.java)) {
            "Unsupported ViewModel: ${modelClass.name}"
        }
        return EntityViewModel(controller) as T
    }
}
