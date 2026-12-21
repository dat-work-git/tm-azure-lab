import type { Contract, Schedule, Shift, Team, User } from '@/types'

export const mockUsers: User[] = [
  { id: 1, username: 'system.demo', fullName: 'Nguyễn Minh Anh', email: 'system@example.test', role: 'SYSTEM_ADMIN', teamId: null, status: 'ACTIVE' },
  { id: 2, username: 'admin.demo', fullName: 'Lê Hoàng Nam', email: 'admin@example.test', role: 'ADMIN', teamId: null, status: 'ACTIVE' },
  { id: 101, username: 'leader.team1', fullName: 'Trần Minh', email: 'tranminh@example.test', phone: '0900000101', role: 'LEADER', teamId: 1, status: 'ACTIVE' },
  { id: 102, username: 'leader.team2', fullName: 'Lê Thảo', email: 'lethao@example.test', phone: '0900000102', role: 'LEADER', teamId: 2, status: 'ACTIVE' },
  { id: 103, username: 'leader.team3', fullName: 'Nguyễn Duy', email: 'nguyenduy@example.test', phone: '0900000103', role: 'LEADER', teamId: 3, status: 'ACTIVE' },
  { id: 111, username: 'member.team1', fullName: 'Phạm Lan', email: 'phamlan@example.test', phone: '0900000111', role: 'USER', teamId: 1, status: 'ACTIVE' },
  { id: 112, username: 'member.team1.2', fullName: 'Nguyễn Huy', email: 'nguyenhuy@example.test', role: 'USER', teamId: 1, status: 'ACTIVE' },
  { id: 113, username: 'member.team1.3', fullName: 'Đỗ Quỳnh', email: 'doquynh@example.test', role: 'USER', teamId: 1, status: 'ACTIVE' },
  { id: 121, username: 'member.team2', fullName: 'Nguyễn Duy Anh', email: 'duyanh@example.test', role: 'USER', teamId: 2, status: 'ACTIVE' },
  { id: 122, username: 'member.team2.2', fullName: 'Phan Vân', email: 'phanvan@example.test', role: 'USER', teamId: 2, status: 'ACTIVE' },
  { id: 131, username: 'member.team3', fullName: 'Lê Thành', email: 'lethanh@example.test', role: 'USER', teamId: 3, status: 'ACTIVE' },
  { id: 132, username: 'member.team3.2', fullName: 'Ngô Việt', email: 'ngoviet@example.test', role: 'USER', teamId: 3, status: 'ACTIVE' }
]

export const mockPasswords: Record<string, string> = {
  'system.demo': 'Demo@12345',
  'admin.demo': 'Demo@12345',
  'leader.team1': 'Demo@12345',
  'leader.team2': 'Demo@12345',
  'leader.team3': 'Demo@12345',
  'member.team1': 'Demo@12345',
  'member.team1.2': 'Demo@12345',
  'member.team1.3': 'Demo@12345',
  'member.team2': 'Demo@12345',
  'member.team2.2': 'Demo@12345',
  'member.team3': 'Demo@12345',
  'member.team3.2': 'Demo@12345'
}

export const mockTeams: Team[] = [
  { id: 1, code: 'TEAM-01', name: 'Team 1', description: 'Kinh doanh khu vực trung tâm', status: 'ACTIVE', leaderUserId: 101 },
  { id: 2, code: 'TEAM-02', name: 'Team 2', description: 'Kinh doanh khu vực phía Đông', status: 'ACTIVE', leaderUserId: 102 },
  { id: 3, code: 'TEAM-03', name: 'Team 3', description: 'Kinh doanh khu vực phía Tây', status: 'ACTIVE', leaderUserId: 103 }
]

export const mockShifts: Shift[] = [
  { id: 1, code: 'MORNING', name: 'Ca sáng', startTime: '10:00:00', endTime: '13:00:00' },
  { id: 2, code: 'AFTERNOON', name: 'Ca chiều', startTime: '14:30:00', endTime: '18:00:00' }
]

const revenue = (roomPrice: number, commission: number, discount: number) => Math.max((roomPrice * commission) / 100 - discount, 0)

export const mockContracts: Contract[] = [
  { id: 1001, ownerUserId: 111, teamId: 1, address: 'Lê Văn Sỹ, Quận 3, TP.HCM', closedDate: '2026-09-14', cleanDate: '2026-09-16', roomPrice: 5000000, depositType: 'MONTH', deposit: 1, contractDuration: 12, source: 'Facebook', customerSupport: 'Không', commission: 100, discountAmount: 500000, revenue: revenue(5000000, 100, 500000), leaderShare: 225000, status: 'ACTIVE' },
  { id: 1002, ownerUserId: 121, teamId: 2, address: 'Trần Hưng Đạo, Quận 1, TP.HCM', closedDate: '2026-09-15', cleanDate: null, roomPrice: 6500000, depositType: 'MONEY', deposit: 3000000, contractDuration: 6, source: 'Giới thiệu', customerSupport: 'Hỗ trợ hồ sơ', commission: 96, discountAmount: 520000, revenue: revenue(6500000, 96, 520000), leaderShare: 286000, status: 'ACTIVE' },
  { id: 1003, ownerUserId: 122, teamId: 2, address: 'Phan Văn Trị, Bình Thạnh, TP.HCM', closedDate: '2026-09-16', cleanDate: '2026-09-17', roomPrice: 7000000, depositType: 'MONTH', deposit: 1, contractDuration: 12, source: 'Website', customerSupport: 'Không', commission: 90, discountAmount: 0, revenue: revenue(7000000, 90, 0), leaderShare: 315000, status: 'CANCELLED' },
  { id: 1004, ownerUserId: 111, teamId: 1, address: 'Nguyễn Thị Minh Khai, Quận 3, TP.HCM', closedDate: '2026-09-17', cleanDate: '2026-09-18', roomPrice: 4800000, depositType: 'MONTH', deposit: 1, contractDuration: 12, source: 'Facebook', customerSupport: 'Không', commission: 85, discountAmount: 408000, revenue: revenue(4800000, 85, 408000), leaderShare: 183600, status: 'ACTIVE' },
  { id: 1005, ownerUserId: 131, teamId: 3, address: 'Cách Mạng Tháng 8, Quận 10, TP.HCM', closedDate: '2026-09-18', cleanDate: null, roomPrice: 5600000, depositType: 'MONEY', deposit: 2500000, contractDuration: 6, source: 'Giới thiệu', customerSupport: 'Đón khách', commission: 90, discountAmount: 0, revenue: revenue(5600000, 90, 0), leaderShare: 252000, status: 'ACTIVE' },
  { id: 1006, ownerUserId: 132, teamId: 3, address: 'Tô Hiến Thành, Quận 10, TP.HCM', closedDate: '2026-09-19', cleanDate: '2026-09-20', roomPrice: 5200000, depositType: 'MONTH', deposit: 1, contractDuration: 12, source: 'Website', customerSupport: 'Không', commission: 90, discountAmount: 0, revenue: revenue(5200000, 90, 0), leaderShare: 234000, status: 'ACTIVE' },
  { id: 1007, ownerUserId: 112, teamId: 1, address: 'Võ Văn Tần, Quận 3, TP.HCM', closedDate: '2026-09-20', cleanDate: null, roomPrice: 4200000, depositType: 'MONEY', deposit: 2000000, contractDuration: 6, source: 'Facebook', customerSupport: 'Không', commission: 80, discountAmount: 100000, revenue: revenue(4200000, 80, 100000), leaderShare: 118000, status: 'ACTIVE' }
]

export const mockSchedules: Schedule[] = mockUsers
  .filter((user) => user.teamId && ['LEADER', 'USER'].includes(user.role))
  .map((user, index) => ({
    id: 5000 + user.id,
    userId: user.id,
    teamId: user.teamId as number,
    weekStart: '2026-09-14',
    version: 0,
    entries: index % 5 === 0 ? [] : [
      { id: 6000 + user.id, shiftDefinitionId: 1, workDate: '2026-09-17', note: null },
      ...(index % 3 === 0 ? [{ id: 7000 + user.id, shiftDefinitionId: 2, workDate: '2026-09-18', note: 'Gặp khách buổi chiều' }] : [])
    ]
  }))
