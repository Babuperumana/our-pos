package com.babuperumana.ourpos.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.babuperumana.ourpos.R
import com.babuperumana.ourpos.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        if (savedInstanceState == null) {
            switchTab(R.id.nav_dashboard)
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            switchTab(item.itemId)
            true
        }
    }

    fun navigateToTab(tabId: Int) {
        binding.bottomNav.selectedItemId = tabId
    }

    private fun switchTab(tabId: Int) {
        val fragment: Fragment = when (tabId) {
            R.id.nav_pos -> PosBillingFragment()
            R.id.nav_inventory -> InventoryFragment()
            R.id.nav_parties -> PartiesFragment()
            R.id.nav_more -> MoreFragment()
            else -> DashboardFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }
}
