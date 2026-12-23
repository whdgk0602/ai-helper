// 디자인 원본의 그림 SVG. 뜻은 옆 글자가 전하므로 모두 장식(alt="")입니다. 로그인 그림만 설명을 붙입니다.
import empty from '../assets/illustrations/empty.svg';
import allClear from '../assets/illustrations/home-all-clear.svg';
import missed from '../assets/illustrations/home-missed.svg';
import loginScene from '../assets/illustrations/login-scene.svg';
import mandarinHappy from '../assets/illustrations/mandarin-happy.svg';
import mandarinSleep from '../assets/illustrations/mandarin-sleep.svg';
import mandarinWorry from '../assets/illustrations/mandarin-worry.svg';
import medTablet from '../assets/illustrations/med-tablet.svg';
import parentMandarin from '../assets/illustrations/parent-1-mandarin.svg';
import parentCamellia from '../assets/illustrations/parent-2-camellia.svg';
import parentPersimmon from '../assets/illustrations/parent-3-persimmon.svg';

function Picture({ src, width, height = width, alt = '' }: { src: string; width: number; height?: number; alt?: string }) {
  return <img src={src} width={width} height={height} alt={alt} style={{ flex: 'none' }} />;
}

export const EmptyPicture = ({ width = 160 }: { width?: number }) => (
  <Picture src={empty} width={width} height={Math.round((width * 156) / 160)} />
);
export const AllClearPicture = () => <Picture src={allClear} width={112} height={120} />;
export const MissedPicture = () => <Picture src={missed} width={112} height={120} />;
export const HappyMandarin = () => <Picture src={mandarinHappy} width={132} />;
export const SleepingMandarin = () => <Picture src={mandarinSleep} width={148} />;
/** 네트워크 오류·불러오기 실패용. 미응답 아이콘을 대신 쓰면 안 됩니다(디자인 README 4번). */
export const WorriedMandarin = () => <Picture src={mandarinWorry} width={132} />;

export const LoginScene = () => (
  <Picture
    src={loginScene}
    width={312}
    height={222}
    alt="약봉투와 물컵, 귤이 놓인 상 위로 약 먹었어요 라는 답장이 떠 있는 그림"
  />
);

/** 약 종류 데이터가 없어 모든 약에 정제 아이콘을 씁니다(리디자인 스펙 2번). */
export const MedIcon = ({ size = 48 }: { size?: number }) => <Picture src={medTablet} width={size} />;

const PARENT_ICONS = [parentMandarin, parentCamellia, parentPersimmon];

/** 귤·동백꽃·감을 등록 순서(id 순)대로 돌려 씁니다. 화면마다 같은 부모님은 같은 아이콘이 됩니다. */
export function ParentIcon({ parentId, parents, size = 56 }: { parentId: number; parents: { id: number }[]; size?: number }) {
  const order = parents.filter((p) => p.id < parentId).length;
  return <Picture src={PARENT_ICONS[order % PARENT_ICONS.length]} width={size} />;
}
