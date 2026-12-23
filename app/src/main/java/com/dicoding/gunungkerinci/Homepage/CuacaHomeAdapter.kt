
package com.dicoding.gunungkerinci.Homepage

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.dicoding.gunungkerinci.databinding.ItemCardCuacaHomeBinding

data class CuacaHomeItem(
    val lokasi: String,
    val suhu: String,
    val keteranganCuaca: String,
    val jumlahPendaki: String,
    val kapasitasPendaki: String,
    val statusGunung: String
)

class CuacaHomeAdapter(
    private var items: List<CuacaHomeItem>,
    private val onItemClick: () -> Unit
) : RecyclerView.Adapter<CuacaHomeAdapter.CuacaViewHolder>() {

    inner class CuacaViewHolder(
        val binding: ItemCardCuacaHomeBinding
    ) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): CuacaViewHolder {
        val binding = ItemCardCuacaHomeBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )

        return CuacaViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: CuacaViewHolder,
        position: Int
    ) {
        val item = items[position]
        val binding = holder.binding

        binding.ketKota.text = item.lokasi
        binding.suhu.text = item.suhu
        binding.ketSuhu.text = item.keteranganCuaca
        binding.pendakiNow.text = item.jumlahPendaki
        binding.JmlpendakiNow.text = item.kapasitasPendaki
        binding.statusGunung.text = item.statusGunung

        binding.root.setOnClickListener {
            onItemClick()
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateData(newItems: List<CuacaHomeItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
