package com.ytmusic.app.di

import com.ytmusic.app.data.api.InnerTubeClient
import com.ytmusic.app.data.repository.MusicRepository
import com.ytmusic.app.ui.screens.home.HomeViewModel
import com.ytmusic.app.ui.screens.explore.ExploreViewModel
import com.ytmusic.app.ui.screens.library.LibraryViewModel
import com.ytmusic.app.ui.screens.login.LoginViewModel
import com.ytmusic.app.ui.screens.player.PlayerViewModel
import com.ytmusic.app.ui.screens.search.SearchViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore

import androidx.room.Room
import com.ytmusic.app.data.db.MusicDatabase

import com.ytmusic.app.utils.DownloadManagerHelper

private val Context.dataStore by preferencesDataStore(name = "ytmusic_prefs")

val appModule = module {
    // Database
    single { 
        Room.databaseBuilder(
            androidContext(),
            MusicDatabase::class.java,
            "ytmusic_db"
        ).fallbackToDestructiveMigration().build()
    }
    single { get<MusicDatabase>().songDao() }

    single { InnerTubeClient() }
    single { androidContext().dataStore }
    single { MusicRepository(get(), get(), get(), androidContext()) }
    single { DownloadManagerHelper(androidContext(), get(), get()) }
    
    viewModel { HomeViewModel(get()) }
    viewModel { ExploreViewModel(get()) }
    viewModel { LibraryViewModel(get()) }
    viewModel { LoginViewModel(get()) }
    viewModel { SearchViewModel(get()) }
    viewModel { PlayerViewModel(get(), get(), androidContext()) }
    viewModel { (artistId: String) -> com.ytmusic.app.ui.screens.artist.ArtistDetailViewModel(get(), artistId) }
}
