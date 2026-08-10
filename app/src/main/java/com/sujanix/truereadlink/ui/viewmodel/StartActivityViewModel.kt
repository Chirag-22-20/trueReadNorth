package com.sujanix.truereadlink.ui.viewmodel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sujanix.truereadlink.data.model.MeterData
import com.sujanix.truereadlink.data.remote.Resource
import com.sujanix.truereadlink.data.repository.UserRepository
import com.sujanix.truereadlink.data.remote.response.AddConsumerResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject


@HiltViewModel
class StartActivityViewModel @Inject constructor(
    private val repository: UserRepository,
) : ViewModel() {

    private val _consumerResponse: MutableLiveData<Resource<AddConsumerResponse>> = MutableLiveData()
    val consumerResponse: LiveData<Resource<AddConsumerResponse>>
        get() = _consumerResponse

    fun addConsumer() = viewModelScope.launch {
        val list:List<MeterData> = repository.getMeterData()

//        list.forEach {
//            val file = File(URI(it.image))
//
//            Log.d("meter", it.toString())
//            _consumerResponse.value = Resource.Loading
//            _consumerResponse.postValue(
//
//                repository.addConsumer(
//                    file,
//                    "push_consumer",
//                    "a46435ecfff41505d1a156462e1aa24b",
//                    it.reading,
//                    it.zone,
//                    it.circle,
//                    it.division,
//                    it.subDivision,
//                    it.address,
//                    it.consumerId,
//                    it.meterId,
//                    it.consumerName,
//                    it.mrId,
//                    it.mdOrKwh,
//
//                    )
//            )
//        }

    }

    fun deleteAll() = viewModelScope.launch{
        repository.deleteAll()
    }



}