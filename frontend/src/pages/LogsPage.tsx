import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { listLogs, STATUS_LABELS } from '../api/logs';

export function LogsPage() {
  const { scheduleId } = useParams<{ scheduleId: string }>();
  const scheduleIdNum = Number(scheduleId);

  const logsQuery = useQuery({
    queryKey: ['logs', scheduleIdNum],
    queryFn: () => listLogs(scheduleIdNum),
  });

  return (
    <div>
      <h2>복용 이력</h2>

      {logsQuery.isLoading && <p>불러오는 중...</p>}

      {logsQuery.data?.length === 0 && <p>기록이 없습니다.</p>}

      <ul>
        {logsQuery.data?.map((log) => (
          <li key={log.id}>
            {log.scheduledAt} — {STATUS_LABELS[log.status]}
            {log.respondedAt && ` (응답: ${log.respondedAt})`}
            {log.sendFailureReason && ` - 발송 실패: ${log.sendFailureReason}`}
          </li>
        ))}
      </ul>
    </div>
  );
}
