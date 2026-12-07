package com.relexica.activities

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.relexica.ThemeManager
import com.relexica.Util
import com.relexica.databinding.FoundWordBinding
import com.relexica.databinding.FoundWordsBinding
import com.relexica.db.*
import com.relexica.lang.Language
import com.relexica.lang.LanguageLabel
import com.relexica.view.CustomTextArrayAdapter

class FoundWordsActivity : AppCompatActivity() {

    private lateinit var binding: FoundWordsBinding
    private lateinit var selectedLanguage: Language

    private val languages = Language.allLanguages.values.toList()

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        ThemeManager.getInstance().applyTheme(this)
        selectedLanguage = Util().getSelectedLanguageOrDefault(this)

        binding = FoundWordsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.foundWordsList.layoutManager = GridLayoutManager(this, calcNumColumns())
        binding.foundWordsList.setHasFixedSize(true)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        com.relexica.WindowInsetsHelper.padTop(binding.toolbar)
        com.relexica.WindowInsetsHelper.padBottom(binding.foundWordsList)

        binding.language.adapter = CustomTextArrayAdapter(this, languages) { LanguageLabel.getLabel(this, it) }
        binding.language.setSelection(languages.indexOf(selectedLanguage))

        binding.language.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(av: AdapterView<*>?, view: View?, index: Int, id: Long) {
                selectedLanguage = languages[index]
                loadWords()
            }

            override fun onNothingSelected(p0: AdapterView<*>?) {}
        }
    }

    private fun calcNumColumns(): Int {
        val widthDp = resources.displayMetrics.run { widthPixels / density }

        return (widthDp / 100).toInt()
    }

    private fun loadWords() {
        val repo = SelectedWordRepository(applicationContext)

        repo.findAllWordsByLanguage(selectedLanguage).observe(this, { words ->
            binding.foundWordsList.adapter = WordsAdapter(words.map { it.word })
        })
    }

    inner class WordsAdapter(val words: List<String>) : RecyclerView.Adapter<ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val binding = FoundWordBinding.inflate(this@FoundWordsActivity.layoutInflater, parent, false)
            return ViewHolder(binding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(words[position])
        }

        override fun getItemCount(): Int {
            return words.size
        }

    }

    inner class ViewHolder(private val binding: FoundWordBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(word: String) {
            binding.text1.text = word
        }

    }

}