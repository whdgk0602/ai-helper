import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import {
  DAYS_OF_WEEK,
  DAY_LABELS,
  deleteSchedule,
  listSchedules,
  registerSchedule,
  setScheduleActive,
} from '../api/schedules';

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
    <div>
      <h2>복약 스케줄</h2>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          registerMutation.mutate();
        }}
      >
        <input placeholder="약 이름" value={medName} onChange={(e) => setMedName(e.target.value)} required />
        <input type="time" value={reminderTime} onChange={(e) => setReminderTime(e.target.value)} required />
        {DAYS_OF_WEEK.map((day) => (
          <label key={day}>
            <input type="checkbox" checked={selectedDays.includes(day)} onChange={() => toggleDay(day)} />
            {DAY_LABELS[day]}
          </label>
        ))}
        <button type="submit" disabled={registerMutation.isPending || selectedDays.length === 0}>
          스케줄 등록
        </button>
      </form>

      {schedulesQuery.isLoading && <p>불러오는 중...</p>}

      <ul>
        {schedulesQuery.data?.map((schedule) => (
          <li key={schedule.id}>
            <Link to={`/schedules/${schedule.id}/logs`}>
              {schedule.medName} ({schedule.reminderTime}, {schedule.daysOfWeek.map((d) => DAY_LABELS[d]).join('/')})
            </Link>
            {' - '}
            {schedule.active ? '활성' : '비활성'}
            <button onClick={() => toggleActiveMutation.mutate({ id: schedule.id, active: !schedule.active })}>
              {schedule.active ? '비활성화' : '활성화'}
            </button>
            <button onClick={() => deleteMutation.mutate(schedule.id)}>삭제</button>
          </li>
        ))}
      </ul>
    </div>
  );
}
