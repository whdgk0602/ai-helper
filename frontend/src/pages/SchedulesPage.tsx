import { CSSProperties, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import {
  DAYS_OF_WEEK,
  DAY_LABELS,
  deleteSchedule,
  listSchedules,
  registerSchedule,
  Schedule,
  setScheduleActive,
} from '../api/schedules';

function summarizeDays(days: string[]): string {
  if (days.length === 7) return '매일';
  return DAYS_OF_WEEK.filter((d) => days.includes(d))
    .map((d) => DAY_LABELS[d])
    .join('·');
}

export function SchedulesPage() {
  const { parentId } = useParams<{ parentId: string }>();
  const parentIdNum = Number(parentId);
  const queryClient = useQueryClient();

  const [medName, setMedName] = useState('');
  const [reminderTime, setReminderTime] = useState('08:00');
  const [selectedDays, setSelectedDays] = useState<string[]>([]);

  const schedulesQuery = useQuery({
    queryKey: ['schedules', parentIdNum],
    queryFn: () => listSchedules(parentIdNum),
  });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['schedules', parentIdNum] });

  const registerMutation = useMutation({
    mutationFn: () => registerSchedule(parentIdNum, { medName, reminderTime, daysOfWeek: selectedDays }),
    onSuccess: () => {
      setMedName('');
      setSelectedDays([]);
      invalidate();
    },
  });

  const toggleActiveMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) => setScheduleActive(id, active),
    onSuccess: invalidate,
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteSchedule(id),
    onSuccess: invalidate,
  });

  const toggleDay = (day: string) => {
    setSelectedDays((prev) => (prev.includes(day) ? prev.filter((d) => d !== day) : [...prev, day]));
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 22 }}>
      <h2 style={{ fontSize: 19 }}>복약 스케줄</h2>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          registerMutation.mutate();
        }}
        style={{
          background: 'var(--surface)',
          border: '1px solid var(--line)',
          borderRadius: 'var(--radius-card)',
          padding: 17,
          display: 'flex',
          flexDirection: 'column',
          gap: 12,
        }}
      >
        <input
          placeholder="약 이름"
          value={medName}
          onChange={(e) => setMedName(e.target.value)}
          required
          style={inputStyle}
        />
        <input
          type="time"
          value={reminderTime}
          onChange={(e) => setReminderTime(e.target.value)}
          required
          style={inputStyle}
        />
        <div style={{ display: 'flex', gap: 6 }}>
          {DAYS_OF_WEEK.map((day) => {
            const selected = selectedDays.includes(day);
            return (
              <button
                type="button"
                key={day}
                onClick={() => toggleDay(day)}
                aria-pressed={selected}
                style={{
                  flex: 1,
                  height: 32,
                  borderRadius: 'var(--radius-chip)',
                  fontSize: 13,
                  fontWeight: 600,
                  background: selected ? 'var(--plum)' : 'var(--paper)',
                  color: selected ? 'var(--paper)' : 'var(--ink-faint)',
                  border: selected ? 'none' : '1px solid var(--line-outer)',
                }}
              >
                {DAY_LABELS[day]}
              </button>
            );
          })}
        </div>
        <button
          type="submit"
          disabled={registerMutation.isPending || selectedDays.length === 0}
          style={{
            height: 50,
            borderRadius: 'var(--radius-block)',
            background: 'var(--plum)',
            color: '#fff',
            fontSize: 15,
            fontWeight: 600,
            opacity: registerMutation.isPending || selectedDays.length === 0 ? 0.5 : 1,
          }}
        >
          스케줄 등록
        </button>
      </form>

      {schedulesQuery.isLoading && <p style={{ color: 'var(--ink-soft)', fontSize: 14.5 }}>불러오는 중...</p>}

      <ul style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
        {schedulesQuery.data?.map((schedule) => (
          <ScheduleCard
            key={schedule.id}
            schedule={schedule}
            onToggleActive={() => toggleActiveMutation.mutate({ id: schedule.id, active: !schedule.active })}
            onDelete={() => deleteMutation.mutate(schedule.id)}
          />
        ))}
      </ul>
    </div>
  );
}

function ScheduleCard({
  schedule,
  onToggleActive,
  onDelete,
}: {
  schedule: Schedule;
  onToggleActive: () => void;
  onDelete: () => void;
}) {
  const inactive = !schedule.active;

  return (
    <li
      style={{
        background: inactive ? 'var(--inactive-bg)' : 'var(--surface)',
        border: `1px solid ${inactive ? 'var(--inactive-border)' : 'var(--line)'}`,
        borderRadius: 'var(--radius-card)',
        overflow: 'hidden',
      }}
    >
      <div style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', padding: '14px 16px 10px' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <span style={{ fontSize: 17, fontWeight: 600, color: inactive ? 'var(--inactive-text)' : 'var(--ink)' }}>
              {schedule.medName}
            </span>
            {inactive && (
              <span
                style={{
                  fontSize: 11.5,
                  fontWeight: 600,
                  padding: '2px 8px',
                  borderRadius: 'var(--radius-pill)',
                  background: 'var(--pending-bg)',
                  color: 'var(--pending-text)',
                }}
              >
                비활성
              </span>
            )}
          </div>
          <div style={{ marginTop: 4, display: 'flex', alignItems: 'baseline', gap: 8 }}>
            <span style={{ fontSize: 23, fontWeight: 600, color: inactive ? 'var(--inactive-text)' : 'var(--plum)' }}>
              {schedule.reminderTime}
            </span>
            {!inactive && (
              <span style={{ fontSize: 13, color: 'var(--ink-faint)' }}>{summarizeDays(schedule.daysOfWeek)}</span>
            )}
          </div>
          {inactive && (
            <p style={{ marginTop: 4, fontSize: 13, color: 'var(--inactive-text)' }}>
              현재 리마인더가 발송되지 않아요.
            </p>
          )}
        </div>

        <Toggle checked={schedule.active} onChange={onToggleActive} />
      </div>

      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          borderTop: '1px solid var(--line)',
          padding: '10px 16px',
          fontSize: 13,
        }}
      >
        <button onClick={onDelete} style={{ color: 'var(--ink-faint)' }}>
          삭제
        </button>
        <Link to={`/schedules/${schedule.id}/logs`} style={{ color: 'var(--ink-soft)' }}>
          복용 이력 보기 ›
        </Link>
      </div>
    </li>
  );
}

function Toggle({ checked, onChange }: { checked: boolean; onChange: () => void }) {
  return (
    <button
      role="switch"
      aria-checked={checked}
      onClick={onChange}
      style={{
        width: 48,
        height: 28,
        borderRadius: 'var(--radius-pill)',
        background: checked ? 'var(--plum)' : 'var(--line-outer)',
        position: 'relative',
        flexShrink: 0,
        padding: 3,
      }}
    >
      <span
        style={{
          display: 'block',
          width: 22,
          height: 22,
          borderRadius: '50%',
          background: '#fff',
          transform: checked ? 'translateX(20px)' : 'translateX(0)',
          transition: 'transform 0.15s ease',
        }}
      />
      <span style={{ position: 'absolute', width: 1, height: 1, overflow: 'hidden', clip: 'rect(0 0 0 0)' }}>
        {checked ? '비활성화' : '활성화'}
      </span>
    </button>
  );
}

const inputStyle: CSSProperties = {
  height: 48,
  borderRadius: 13,
  background: 'var(--paper)',
  border: '1px solid var(--line-outer)',
  padding: '0 14px',
  fontSize: 15,
};
