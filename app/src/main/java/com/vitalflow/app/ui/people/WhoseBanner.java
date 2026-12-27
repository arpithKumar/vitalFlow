package com.vitalflow.app.ui.people;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;

import com.vitalflow.app.data.people.CurrentPerson;
import com.vitalflow.app.data.people.PeopleRepository;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.R;
import com.vitalflow.app.databinding.LayoutWhoseBannerBinding;
import com.vitalflow.app.utils.AppLog;

/**
 * Shows whose data a screen holds while someone else is shown ("You're looking at Mum's medicines"),
 * in their colour, with "Switch to you". Hidden while you are shown, so nothing changes for anyone
 * who hasn't added a family member.
 */
public final class WhoseBanner {

    private WhoseBanner() { }

    /**
     * @param area the area this screen is about ({@link Person#AREAS}, e.g. "Cycle"), or null for
     *             Home. When it isn't tracked for them the banner says so, with a "Track Cycle" button.
     */
    public static void bind(LifecycleOwner owner, LayoutWhoseBannerBinding banner, PeopleRepository people,
                            CurrentPerson current, @StringRes int text, @Nullable String area) {
        banner.btnWhoseSwitch.setOnClickListener(v -> current.set(null));
        people.shown().observe(owner, shown -> show(banner, people, shown.person(), text, area));
    }

    private static void show(LayoutWhoseBannerBinding banner, PeopleRepository people, Person person,
                             @StringRes int text, @Nullable String area) {
        View root = banner.getRoot();
        if (person == null) {
            root.setVisibility(View.GONE);
            return;
        }
        Context context = root.getContext();
        int hue = ContextCompat.getColor(context, PersonLook.hue(person.hue));
        int wash = ContextCompat.getColor(context, PersonLook.wash(person.hue));
        root.setBackgroundTintList(ColorStateList.valueOf(wash));
        banner.tvWhoseInitial.setBackgroundTintList(ColorStateList.valueOf(hue));
        banner.tvWhoseInitial.setTextColor(wash);
        banner.tvWhoseInitial.setText(PersonLook.initial(person.name));
        boolean untracked = area != null && !person.tracks(area);
        if (untracked) {
            String label = context.getString(PersonLook.AREA_LABELS.get(Person.AREAS.indexOf(area)));
            banner.tvWhoseText.setText(context.getString(R.string.whose_not_tracked, person.firstName(), label));
            banner.btnWhoseTrack.setText(context.getString(R.string.whose_track, label));
            banner.btnWhoseTrack.setOnClickListener(v -> {
                v.setEnabled(false);
                person.tracks = person.tracks.isEmpty() ? area : person.tracks + "," + area;
                // Not tied to the screen: once tapped, the change is always saved.
                io.reactivex.rxjava3.disposables.Disposable unused = people.save(person)
                        .subscribeOn(io.reactivex.rxjava3.schedulers.Schedulers.io())
                        .subscribe(() -> { }, e -> AppLog.error("WhoseBanner", "Area not turned on", e));
            });
        } else {
            banner.tvWhoseText.setText(context.getString(text, person.firstName()));
        }
        banner.btnWhoseTrack.setEnabled(true);
        banner.btnWhoseTrack.setVisibility(untracked ? View.VISIBLE : View.GONE);
        root.setVisibility(View.VISIBLE);
    }
}
