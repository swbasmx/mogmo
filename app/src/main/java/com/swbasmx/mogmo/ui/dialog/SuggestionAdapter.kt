package com.swbasmx.mogmo.ui.dialog

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.TextView
import com.swbasmx.mogmo.R

class SuggestionAdapter(
    context: Context,
    items: List<String>,
    private val iconRes: Int
) : ArrayAdapter<String>(context, R.layout.item_suggestion, R.id.suggestionText, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
        createView(position, convertView, parent)

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
        createView(position, convertView, parent)

    private fun createView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.item_suggestion, parent, false)
        view.findViewById<TextView>(R.id.suggestionText).text = getItem(position)
        view.findViewById<ImageView>(R.id.suggestionIcon).setImageResource(iconRes)
        return view
    }
}
