WITH work AS (
    SELECT t.upid, s.ts, s.ts + s.dur AS end_ts
    FROM slice s JOIN thread_track tt ON tt.id = s.track_id JOIN thread t USING (utid)
    WHERE s.name GLOB 'InputLab/*' AND s.dur > 0
), frames AS (
    SELECT frame.ts, lead(frame.ts) OVER (ORDER BY frame.ts) AS next_ts
    FROM actual_frame_timeline_slice frame
    JOIN work ON work.upid = frame.upid
    WHERE frame.dur > 0
)
SELECT count(*) AS overlapping_frame_intervals,
       round(max(frames.next_ts - frames.ts) / 1e6, 3) AS longest_app_frame_gap_ms
FROM frames JOIN work ON frames.next_ts > work.ts AND frames.ts < work.end_ts;
