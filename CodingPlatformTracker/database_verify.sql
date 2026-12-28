USE coding_platform_tracker;

-- Expected core and enhanced feature tables. Every listed table should appear once.
SELECT table_name
FROM information_schema.tables
WHERE table_schema = DATABASE()
  AND table_name IN (
    'users', 'problems', 'bookmarks', 'practice_goals', 'revisions',
    'revision_history', 'practice_plan_items', 'bookmark_details',
    'problem_attempts', 'revision_sessions', 'coding_sessions',
    'planner_preferences', 'practice_plan_item_meta'
  )
ORDER BY table_name;

-- Required planner/revision columns. This helps diagnose an older database schema.
SELECT table_name, column_name
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND (
    (table_name = 'practice_plan_items' AND column_name IN ('id','user_id','period_type','plan_date','problem_id','position_no','item_status'))
    OR (table_name = 'practice_plan_item_meta' AND column_name IN ('item_id','task_type','rationale','estimated_minutes','task_date','priority_score'))
    OR (table_name = 'revisions' AND column_name IN ('id','user_id','problem_id','solution_notes','next_revision','last_revised','revision_count','status'))
    OR (table_name = 'problem_attempts' AND column_name IN ('id','user_id','problem_id','attempt_result','time_spent_minutes','approach_notes','mistake_notes','attempted_at'))
    OR (table_name = 'planner_preferences' AND column_name IN ('user_id','period_type','goal_date','difficulty_focus','include_revisions','include_bookmarks'))
  )
ORDER BY table_name, ordinal_position;
