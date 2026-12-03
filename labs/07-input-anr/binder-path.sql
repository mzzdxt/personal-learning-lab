INCLUDE PERFETTO MODULE android.binder;

SELECT slice.name, txn.client_pid, txn.client_tid, txn.server_pid, txn.server_tid,
       txn.is_sync, round(txn.client_dur / 1e6, 3) AS client_ms
FROM android_binder_txns txn
JOIN thread_track ON thread_track.utid = txn.client_utid
JOIN slice ON slice.track_id = thread_track.id
    AND txn.client_ts >= slice.ts
    AND txn.client_ts + txn.client_dur <= slice.ts + slice.dur
WHERE slice.name GLOB 'FeedAnr/BinderOn*' AND txn.is_sync AND txn.client_dur >= 5000000000
ORDER BY txn.client_dur DESC;
