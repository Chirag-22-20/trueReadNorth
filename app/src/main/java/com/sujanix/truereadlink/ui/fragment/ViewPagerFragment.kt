package com.sujanix.truereadlink.ui.fragment

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayoutMediator
import com.sujanix.truereadlink.ui.viewmodel.MLExecutionViewModel
import com.sujanix.truereadlink.ui.activity.MainActivity
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.adapter.ViewPagerAdapter
import com.sujanix.truereadlink.databinding.FragmentViewpagerBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ViewPagerFragment: Fragment(R.layout.fragment_viewpager) {

    lateinit var binding: FragmentViewpagerBinding
    private val viewModel: MLExecutionViewModel by viewModels()
    private lateinit var viewPager2: ViewPager2
    var showPf = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding = FragmentViewpagerBinding.bind(view)

        val extras = (activity as MainActivity).intent.extras
        val readingType = extras?.getString("REQ_READING_VALUES")
        val fragmentList = if (readingType != "KVAH") {
            arrayListOf(KwhFragment(), MdFragment())
        } else {
            arrayListOf(KwhFragment(), MdFragment(), PowerFactorFragment())
        }

        val viewPagerAdapter = ViewPagerAdapter(fragmentList, this)
        binding.apply {
            viewPager2 = viewpager
            viewpager.adapter = viewPagerAdapter
            TabLayoutMediator(tabLayout, viewpager) { tab, position ->
                if (readingType == "KVAH") {
                    when (position) {
                        0 -> {
                            tab.text = "KwH/KVAH"
                        }
                        1 -> {
                            tab.text = "Maximum Demand"
                        }
                        2 -> {
                            tab.text = "Power Factor"
//                        tab.view.isClickable = showPf
                        }
                    }
                } else {
                    when (position) {
                        0 -> {
                            tab.text = "KwH/KVAH"
                        }
                        1 -> {
                            tab.text = "Maximum Demand"
                        }
                    }
                }

            }.attach()
        }
    }
}