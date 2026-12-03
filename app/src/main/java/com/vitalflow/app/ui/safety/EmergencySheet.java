package com.vitalflow.app.ui.safety;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.EmergencyCheck;
import com.vitalflow.app.databinding.ViewEmergencyCardBinding;
import com.vitalflow.app.utils.UiUtils;

/** The emergency card on its own, for places outside the chat (for example voice logging). */
public class EmergencySheet extends BottomSheetDialogFragment {

    private static final String TAG = "EmergencySheet";
    private static final String ARG_KIND = "kind";

    public static void show(FragmentManager fragmentManager, EmergencyCheck.Kind kind) {
        if (fragmentManager.isStateSaved() || fragmentManager.findFragmentByTag(TAG) != null) return;
        EmergencySheet sheet = new EmergencySheet();
        Bundle args = new Bundle();
        args.putString(ARG_KIND, kind.name());
        sheet.setArguments(args);
        sheet.show(fragmentManager, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        FrameLayout frame = new FrameLayout(requireContext());
        frame.setBackgroundResource(R.drawable.bg_bottom_sheet_solid);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        frame.setPadding(pad, pad * 2, pad, pad * 2);
        ViewEmergencyCardBinding card = ViewEmergencyCardBinding.inflate(inflater, frame, true);
        EmergencyCard.bind(card, EmergencyCheck.Kind.valueOf(requireArguments().getString(ARG_KIND)));
        return frame;
    }
}
