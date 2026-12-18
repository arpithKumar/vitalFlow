package com.vitalflow.app.data.account;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Which photo the avatar shows: the person's own, the Google one, or the first letter. */
public class ProfilePhotoTest {

    @Test
    public void nothingChosenYet_googlePhotoIfThereIsOne() {
        assertEquals(ProfilePhoto.Mode.GOOGLE, ProfilePhoto.choose(null, true, false));
        assertEquals(ProfilePhoto.Mode.NONE, ProfilePhoto.choose(null, false, false));
    }

    @Test
    public void ownPhoto_onlyWhileItsFileIsThere() {
        assertEquals(ProfilePhoto.Mode.CUSTOM, ProfilePhoto.choose("CUSTOM", true, true));
        assertEquals(ProfilePhoto.Mode.GOOGLE, ProfilePhoto.choose("CUSTOM", true, false));
        assertEquals(ProfilePhoto.Mode.NONE, ProfilePhoto.choose("CUSTOM", false, false));
    }

    @Test
    public void removed_staysRemoved_evenWithAGooglePhoto() {
        assertEquals(ProfilePhoto.Mode.NONE, ProfilePhoto.choose("NONE", true, true));
    }

    @Test
    public void googleChosen_butTheAccountHasNone_letter() {
        assertEquals(ProfilePhoto.Mode.NONE, ProfilePhoto.choose("GOOGLE", false, false));
    }

    @Test
    public void unknownValue_treatedAsNothingChosen() {
        assertEquals(ProfilePhoto.Mode.GOOGLE, ProfilePhoto.choose("SOMETHING", true, false));
    }
}
