package com.example.dagdy

import com.google.firebase.auth.FirebaseAuth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.storage.Storage
import kotlinx.coroutines.tasks.await

object SupabaseManager {

    val client by lazy {

        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY
        ) {

            accessToken = {
                FirebaseAuth.getInstance()
                    .currentUser
                    ?.getIdToken(false)
                    ?.await()
                    ?.token
            }

            install(Storage)
        }
    }
}