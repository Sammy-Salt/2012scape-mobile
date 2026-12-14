package net.kdt.pojavlaunch.prefs.screens;


import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceFragmentCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

/**
 * Preference for the main screen, any sub-screen should inherit this class for consistent behavior,
 * overriding only onCreatePreferences
 */
public class LauncherPreferenceFragment extends PreferenceFragmentCompat implements SharedPreferences.OnSharedPreferenceChangeListener {

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        view.setBackgroundColor(Color.parseColor("#232323"));
        super.onViewCreated(view, savedInstanceState);
    }

    @Override
    public void onCreatePreferences(Bundle b, String str) {
        addPreferencesFromResource(R.xml.pref_main);
        if (getContext() == null) return;
        setupMemory();
        setupPresets();
    }

    /** Game memory slider (the same "allocation" setting the launcher already had). */
    private void setupMemory() {
        net.kdt.pojavlaunch.prefs.CustomSeekBarPreference seek = findPreference("allocation");
        if (seek == null) return;
        int deviceRam = net.kdt.pojavlaunch.Tools.getTotalDeviceMemory(getContext());
        int maxRam;
        if (net.kdt.pojavlaunch.utils.Architecture.is32BitsDevice() || deviceRam < 2048) maxRam = Math.min(1000, deviceRam);
        else maxRam = deviceRam - (deviceRam < 3064 ? 800 : 1024);
        seek.setMin(256);
        seek.setMax(maxRam);
        // Showing the slider must not count as the user choosing a value, so undo the write setValue makes.
        android.content.SharedPreferences sp = getPreferenceManager().getSharedPreferences();
        boolean chosen = sp.contains("allocation");
        seek.setValue(LauncherPreferences.PREF_RAM_ALLOCATION);
        if (!chosen) sp.edit().remove("allocation").apply();
        seek.setSuffix(" MB");
    }

    /**
     * Presets only fill in the other settings when the user picks one. Changing any of those settings
     * by hand moves the preset back to Custom.
     */
    private void setupPresets() {
        final androidx.preference.ListPreference preset = findPreference("perfPreset");
        final androidx.preference.ListPreference res = findPreference("renderRes");
        final androidx.preference.ListPreference fps = findPreference("fpsCap");
        final androidx.preference.ListPreference bots = findPreference("botCount");
        if (preset == null || res == null || fps == null || bots == null) return;
        preset.setOnPreferenceChangeListener((pref, value) -> {
            String v = String.valueOf(value);
            if ("low".equals(v)) { res.setValue("960"); fps.setValue("30"); bots.setValue("25"); }
            else if ("balanced".equals(v)) { res.setValue("1080"); fps.setValue("60"); bots.setValue("50"); }
            else if ("high".equals(v)) { res.setValue("1200"); fps.setValue("60"); bots.setValue("100"); }
            return true;
        });
        androidx.preference.Preference.OnPreferenceChangeListener toCustom = (pref, value) -> {
            preset.setValue("custom");
            return true;
        };
        res.setOnPreferenceChangeListener(toCustom);
        fps.setOnPreferenceChangeListener(toCustom);
        bots.setOnPreferenceChangeListener(toCustom);
    }

    @Override
    public void onResume() {
        super.onResume();
        getPreferenceManager().getSharedPreferences().registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onPause() {
        getPreferenceManager().getSharedPreferences().unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String s) {
        LauncherPreferences.loadPreferences(getContext());
    }


}
