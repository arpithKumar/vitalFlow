package com.vitalflow.app.data.account;

import com.vitalflow.app.data.dao.AppDao;

import javax.inject.Inject;

import io.reactivex.rxjava3.core.Single;

/** Reads {@link FocusCounts} for the focus area screens (screens never use AppDao). */
public class FocusLogs {

    private final AppDao dao;

    @Inject
    public FocusLogs(AppDao dao) {
        this.dao = dao;
    }

    public Single<FocusCounts> counts() {
        return dao.focusCounts();
    }
}
