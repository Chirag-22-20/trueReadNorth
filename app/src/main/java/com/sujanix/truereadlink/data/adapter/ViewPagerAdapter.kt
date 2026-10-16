package com.sujanix.truereadlink.data.adapter

import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter

class ViewPagerAdapter(private val fragmentList: List<Fragment>,
    fm: Fragment): FragmentStateAdapter(fm) {
    override fun getItemCount(): Int { return fragmentList.size }

    override fun createFragment(position: Int): Fragment {
        return fragmentList[position]
    }
}