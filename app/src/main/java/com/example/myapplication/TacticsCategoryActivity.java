package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import androidx.appcompat.app.AppCompatActivity;

public class TacticsCategoryActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tactics_category);

        Button offenseBtn = findViewById(R.id.offenseButton);
        Button defenseBtn = findViewById(R.id.defenseButton);

        offenseBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, TacticsListActivity.class);
            i.putExtra("category", "offense");
            startActivity(i);
        });

        defenseBtn.setOnClickListener(v -> {
            Intent i = new Intent(this, TacticsListActivity.class);
            i.putExtra("category", "defense");
            startActivity(i);
        });
    }
}
