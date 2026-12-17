package com.dicoding.gunungkerinci.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.dicoding.gunungkerinci.Login.LoginActivity
import com.dicoding.gunungkerinci.R
import com.dicoding.gunungkerinci.databinding.FragmentProfileBinding
import com.dicoding.gunungkerinci.network.ApiConfig
import kotlinx.coroutines.launch
import com.bumptech.glide.Glide

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // nothing here for now
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // FOTO PROFIL DEFAULT
        binding.fotoProfile.setImageResource(R.drawable.akundefault)

        //KLIK ISI BIODATA -> PINDAH PAGE
        binding.btnIsiBiodata.setOnClickListener {
            val intent = Intent(requireContext(), ProfileDataPribadiActivity::class.java)
            startActivity(intent)
        }

        //KLIK DATA PRIBADI
        binding.dataPribadi.setOnClickListener {
            val intent = Intent(requireContext(), ProfileDataPribadiActivity::class.java)
            startActivity(intent)
        }

        //KLIK KATA SANDI
        binding.kataSandi.setOnClickListener {
            val intent = Intent(requireContext(), ProfileKataSandiActivity::class.java)
            startActivity(intent)
        }

        //KLIK TENTANG APLIKASI
        binding.tentangApk.setOnClickListener {
            val intent = Intent(requireContext(), ProfileAboutAppActivity::class.java)
            startActivity(intent)
        }

        binding.layanan.setOnClickListener {

            val nomorAdmin = "6285162839410"

            val pesan = "Halo admin, saya ingin menghubungi layanan bantuan pengguna aplikasi e-ticket Gunung Kerinci."

            val url = "https://wa.me/$nomorAdmin?text=${java.net.URLEncoder.encode(pesan, "UTF-8")}"

            val intent = Intent(Intent.ACTION_VIEW)
            intent.data = android.net.Uri.parse(url)

            startActivity(intent)
        }
        // Tombol Logout (langsung kembali ke LoginActivity)
        binding.textLogout.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Logout")
                .setMessage("Apakah Anda yakin ingin keluar?")
                .setPositiveButton("Ya") { _, _ ->
                    doLogout()
                }
                .setNegativeButton("Batal", null)
                .show()
        }

    }

    override fun onResume() {
        super.onResume()

        getProfile()
    }

    private fun getProfile() {
        val token = requireContext()
            .getSharedPreferences("auth", 0)
            .getString("token", null)

        if (token.isNullOrEmpty()) {
            showDefaultProfile()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // 1. Periksa status identitas pendaki terlebih dahulu
                val identityResponse = ApiConfig
                    .getApiService(requireContext())
                    .getPendakiIdentity("Bearer $token")

                if (!identityResponse.isSuccessful ||
                    identityResponse.body()?.success != true ||
                    identityResponse.body()?.data == null
                ) {
                    showDefaultProfile()
                    return@launch
                }

                val identity = identityResponse.body()!!.data!!

                // 2. Jika id_bio masih null, berarti biodata belum diisi
                if (identity.id_bio.isNullOrBlank()) {
                    showDefaultProfile()
                    return@launch
                }

                //3. Jika id_bio tersedia, ambil biodata pengguna
                val profileResponse = ApiConfig
                    .getApiService(requireContext())
                    .getProfile("Bearer $token")

                if (!profileResponse.isSuccessful ||
                    profileResponse.body()?.data == null
                ) {
                    showDefaultProfile()
                    return@launch
                }

                val data = profileResponse.body()!!.data

                // Hindari nama null null
                val fullName = listOf(
                    data.first_name.orEmpty().trim(),
                    data.last_name.orEmpty().trim()
                )
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                    .ifBlank { "Pengguna" }

                binding.tvUserName.text = fullName

                // Tampilkan foto profil
                val avatarUrl = data.avatar

                if (!avatarUrl.isNullOrBlank()) {
                    Glide.with(this@ProfileFragment)
                        .load(ApiConfig.getImageUrl(avatarUrl))
                        .placeholder(R.drawable.akundefault)
                        .error(R.drawable.akundefault)
                        .into(binding.fotoProfile)
                } else {
                    binding.fotoProfile.setImageResource(R.drawable.akundefault)
                }

                // Biodata sudah tersedia
                binding.cardWarning.visibility = View.GONE
                binding.btnIsiBiodata.visibility = View.GONE

                // 4. Tampilkan status verifikasi
                when (identity.status_verifikasi) {
                    "verified" -> {
                        binding.tvStatusBelum.visibility = View.GONE
                        binding.tvStatusSudah.visibility = View.VISIBLE
                        binding.tvStatusSudah.text =
                            "ID Pendaki: ${identity.id_bio}"
                    }

                    "unverified" -> {
                        binding.tvStatusSudah.visibility = View.GONE
                        binding.tvStatusBelum.visibility = View.VISIBLE
                        binding.tvStatusBelum.text = "Akun Anda di Unverified Admin"
                    }

                    else -> {
                        binding.tvStatusSudah.visibility = View.GONE
                        binding.tvStatusBelum.visibility = View.VISIBLE
                        binding.tvStatusBelum.text =
                            "Akun sedang diverifikasi admin"
                    }
                }

                // Simpan informasi profil
                requireContext()
                    .getSharedPreferences("profile_data", 0)
                    .edit()
                    .putBoolean("is_biodata_filled", true)
                    .putString("user_name", fullName)
                    .putString(
                        "verification_status",
                        identity.status_verifikasi
                    )
                    .putString("id_pendaki", identity.id_bio)
                    .apply()

            } catch (e: Exception) {
                e.printStackTrace()
                showDefaultProfile()
            }
        }
    }

    private fun getPendakiIdentity(token: String) {
        lifecycleScope.launch {
            try {
                val response = ApiConfig
                    .getApiService(requireContext())
                    .getPendakiIdentity("Bearer $token")

                if (response.isSuccessful &&
                    response.body()?.data != null) {
                    val data = response.body()!!.data

                    when (data?.status_verifikasi) {
                        "verified" -> {
                            binding.tvStatusBelum.visibility = View.GONE
                            binding.tvStatusSudah.visibility = View.VISIBLE
                            binding.tvStatusSudah.text = "ID Pendaki: ${data.id_bio}"
                            requireContext()
                                .getSharedPreferences("profile_data", 0)
                                .edit()
                                .putString(
                                    "verification_status",
                                    "verified"
                                )
                                .putString(
                                    "id_pendaki",
                                    data.id_bio
                                )
                                .apply()
                        }
                        else -> {
                            binding.tvStatusSudah.visibility = View.GONE
                            binding.tvStatusBelum.visibility = View.VISIBLE
                            binding.tvStatusBelum.text = "Akun sedang diverifikasi admin"
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun doLogout() {
        val pref = requireContext().getSharedPreferences("auth", 0)
        val token = pref.getString("token", null)

        if (token.isNullOrEmpty()) {
            goToLogin()
            return
        }

        lifecycleScope.launch {
            try {
                ApiConfig.getApiService(requireContext())
                    .logout("Bearer $token")
                // Apapun respon server → logout lokal
                clearSession()
                goToLogin()
            } catch (e: Exception) {
                // Kalau API error → tetap logout lokal
                clearSession()
                goToLogin()
            }
        }
    }

    private fun clearSession() {
        val pref = requireContext().getSharedPreferences("auth", 0)
        pref.edit()
            .clear()
            .apply()
    }

    private fun goToLogin() {
        val intent = Intent(requireContext(), LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        activity?.finish()
    }

    //DEFAULT UI BELUM DIISI
    private fun showDefaultProfile() {
        binding.tvUserName.text = "Pengguna Baru"

        binding.fotoProfile.setImageResource(R.drawable.akundefault)

        binding.btnIsiBiodata.visibility = View.VISIBLE

        binding.cardWarning.visibility = View.VISIBLE

        binding.tvStatusBelum.visibility = View.VISIBLE
        binding.tvStatusBelum.text = "Akun belum divalidasi"

        binding.tvStatusSudah.visibility = View.GONE

        requireContext()
            .getSharedPreferences("profile_data", 0)
            .edit()
            .putBoolean("is_biodata_filled", false)
            .remove("user_name")
            .remove("id_pendaki")
            .remove("verification_status")
            .apply()
    }


    override fun onDestroy() {
        super.onDestroy()
        _binding = null
    }

}
