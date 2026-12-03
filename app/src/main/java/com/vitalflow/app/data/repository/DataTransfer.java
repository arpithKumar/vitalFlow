package com.vitalflow.app.data.repository;

import android.content.Context;
import android.net.Uri;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.repair.StoredDateRepairJob;
import com.vitalflow.app.utils.DataExportHelper;
import com.vitalflow.app.utils.DataImportHelper;

import javax.inject.Inject;
import javax.inject.Singleton;

/** "Export My Data" and "Restore from Excel", so screens don't need the database. */
@Singleton
public class DataTransfer {

    private final AppDao dao;
    private final StoredDateRepairJob dateRepair;

    @Inject
    public DataTransfer(AppDao dao, StoredDateRepairJob dateRepair) {
        this.dao = dao;
        this.dateRepair = dateRepair;
    }

    /** Writes every record to an Excel file in Downloads and offers to share it. */
    public void export(Context context) {
        DataExportHelper.exportData(context, dao);
    }

    /** Reads records from an Excel file the person picked; the result arrives on the main thread. */
    public void restore(Context context, Uri file, DataImportHelper.ImportCallback callback) {
        DataImportHelper.restoreFromExcel(context, file, dao, dateRepair, callback);
    }
}
