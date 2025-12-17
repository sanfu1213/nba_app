package com.example.myapplication.minigames.runner;

import android.graphics.RectF;

public class Defender {
    public float x, y, radius;
    public Defender(float x, float y, float r) { this.x=x; this.y=y; this.radius=r; }
    public RectF getBounds() { return new RectF(x - radius, y - radius, x + radius, y + radius); }
}
